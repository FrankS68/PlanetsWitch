"""Corrects the names of the other players in existing game analyses.

Files written before tools/occupancy.py existed name the last player of a slot for all turns. This
gives every message and contact the player who had the slot in that turn. Needs one request per
game (game/loadinfo), no turns are loaded; running it again changes nothing.

Usage: python -I tools/relabel_players.py
"""
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from game_analysis import read_json  # noqa: E402
from occupancy import Occupancy  # noqa: E402
from player_analysis import OUTPUT_DIR, api  # noqa: E402
from postmortem import write_json  # noqa: E402


def relabel(analysis, occupancy):
    """returns whether something changed"""
    def name_at(slot, turn):
        stay = occupancy.present(slot, turn)
        return stay["username"] if stay else occupancy.label(slot, turn)

    old = {"messages": [dict(message) for message in analysis["messages"]], "contacts": analysis["contacts"]}
    # several slots can be called "?"; their messages keep the slot of the first recipient
    slots = {contact["username"]: contact["slot"] for contact in reversed(analysis["contacts"])}
    contacts = {}

    def contact(slot, turn):
        name = name_at(slot, turn)
        return contacts.setdefault((slot, name), {
            "slot": slot, "username": name, "race": occupancy.race(slot, turn), "firstMessageTurn": None,
            "sent": 0, "received": 0, "ambassadorSentTurn": None, "ambassadorReceivedTurn": None})

    for before in analysis["contacts"]:
        for key in ("ambassadorSentTurn", "ambassadorReceivedTurn"):
            if before[key]:
                entry = contact(before["slot"], before[key])
                entry[key] = min(entry[key] or before[key], before[key])
    for message in analysis["messages"]:
        turn = message["turn"]
        recipients = [slots.get(name) for name in message["recipients"]]
        for slot in recipients:
            if slot is None:
                raise ValueError("unknown recipient in turn %d" % turn)
            entry = contact(slot, turn)
            entry["sent" if message["direction"] == "out" else "received"] += 1
            entry["firstMessageTurn"] = min(entry["firstMessageTurn"] or turn, turn)
        message["recipients"] = [name_at(slot, turn) for slot in recipients]
        message["username"] = name_at(message["slot"], turn)
    analysis["contacts"] = sorted(contacts.values(), key=lambda entry: entry["slot"])
    return analysis["messages"] != old["messages"] or analysis["contacts"] != old["contacts"]


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    files = {path: read_json(path) for path in sorted(OUTPUT_DIR.glob("game*-slot*.json"))}
    games = sorted({analysis["gameId"] for analysis in files.values()})
    with ThreadPoolExecutor(4) as pool:
        infos = dict(zip(games, pool.map(lambda game: api("game/loadinfo", gameid=game), games)))
    changed = 0
    for path, analysis in files.items():
        try:
            if relabel(analysis, Occupancy(infos[analysis["gameId"]], api)):
                write_json(path, analysis)
                changed += 1
                print("corrected", path.name)
        except (KeyError, ValueError) as error:
            print("skipped", path.name, repr(error))
    print("%d of %d files corrected" % (changed, len(files)))


if __name__ == "__main__":
    main()
