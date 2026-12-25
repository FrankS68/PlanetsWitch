"""Review of the messages one player exchanged in one finished game: contradictions and oddities.

Reads all turns of the slot via game/loadturn like postmortem.py and writes
data/analysis/dialogue-game<id>-slot<slot>.json with
- partners: per other player the messages, and what happened between the two according to the turn
  files: battles, planets won and lost, ships lost, and every change of the diplomatic status
- "review": the assessment by Claude (written by tools/dossier_run.py) with its findings; each finding
  names the ids of the messages it is based on. Kept when the file is rewritten.
The messages themselves stay in the game analysis (game<id>-slot<slot>.json), which is rewritten
here: files from before 2026-12-25 lack the message ids and with them the order within a turn.

Usage: python -I tools/dialogue.py <gameId> <slot> [username]
  without username the last player of the slot
  numbers only; "dossier_run.py dialogue <gameId> <slot> [username]" adds the review
"""
import argparse
import json
import sys
from collections import Counter
from datetime import datetime
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from game_analysis import read_json  # noqa: E402
from occupancy import RACES, slot_file  # noqa: E402
from player_analysis import OUTPUT_DIR  # noqa: E402
from postmortem import Observer, file_of as postmortem_file_of, read_slot, write_json  # noqa: E402

# "relationto" and "relationfrom" of the turn files
RELATIONS = {-1: "blockiert", 0: "keine", 1: "Botschafter", 2: "sichere Passage", 3: "geteilte Aufklärung",
             4: "volle Allianz"}
# all messages together; above it the long ones are shortened
MAX_CHARACTERS = 120_000
TEXT_LIMITS = (2000, 1000, 600, 400, 250, 150, 80)
CONFIDENCES = ("belegt", "wahrscheinlich", "unsicher")


def file_of(player):
    return slot_file(OUTPUT_DIR, "dialogue-game", player["gameId"], player["slot"], player["username"],
                     player["accountId"], read_json)


class DialogueObserver(Observer):
    """notes the changes of the diplomatic status, too"""

    def __init__(self, loader, slot):
        super().__init__(loader, slot)
        self.relations, self.relation_changes = {}, []

    def observe(self, turn, data):
        super().observe(turn, data)
        for relation in data.get("relations", []):
            other = relation["playertoid"]
            if relation["playerid"] != self.slot or other == self.slot:
                continue
            now = (relation["relationto"], relation["relationfrom"])
            before = self.relations.get(other, (0, 0))
            self.relations[other] = now
            for index, side in enumerate(("own", "other")):
                if now[index] != before[index]:
                    self.relation_changes.append({
                        "turn": turn, "slot": other, "side": side,
                        "before": RELATIONS.get(before[index], str(before[index])),
                        "after": RELATIONS.get(now[index], str(now[index]))})


def create(game_id, slot, username=None):
    """computes and stores the numbers and the messages; returns the dialogue file's content"""
    observer, analysis, game, player, occupancy, turns = read_slot(game_id, slot, username, DialogueObserver)
    write_json(postmortem_file_of(player, "game"), analysis)

    def race(number, turn):
        name = occupancy.race(number, turn)
        return "%s (%d)" % (name, RACES.index(name)) if name else "?"

    partners = {}

    def partner(number, name, turn):
        return partners.setdefault((number, name), {
            "slot": number, "username": name, "race": race(number, turn), "sent": 0, "received": 0,
            "battles": Counter(), "shipsLost": Counter(), "planetsWon": [], "planetsLost": [], "relations": []})

    for contact in analysis["contacts"]:
        if contact["sent"] or contact["received"]:
            found = partner(contact["slot"], contact["username"], contact["firstMessageTurn"])
            found["sent"], found["received"] = contact["sent"], contact["received"]

    def at(event, key="opponent"):
        return partner(event[key], occupancy.label(event[key], event["turn"]), event["turn"])

    for battle in observer.battles:
        if battle["opponent"]:
            at(battle)["battles"][battle["turn"]] += 1
    for loss in observer.losses:
        if loss["opponent"]:
            at(loss)["shipsLost"][loss["turn"]] += 1
    for change in observer.planet_changes:
        if change["opponent"]:
            at(change)["planetsWon" if change["won"] else "planetsLost"].append(
                {"turn": change["turn"], "planet": change["planet"], "planetId": change["planetId"]})
    for change in observer.relation_changes:
        at(change, "slot")["relations"].append({key: change[key] for key in ("turn", "side", "before", "after")})

    result = dict(player, gameName=game["gameName"].strip(), race=race(slot, turns[-1]), outcome=game["outcome"],
                  winners=[name.strip() for name in game["winners"]], turns=game["turns"],
                  generated=datetime.now().isoformat(timespec="seconds"),
                  messages=sum(1 for message in analysis["messages"] if message["text"].strip()),
                  alliances=game["alliances"], deaths=game["deaths"],
                  partners=sorted(partners.values(), key=lambda found: -(found["sent"] + found["received"])))
    target = file_of(player)
    if target.exists():
        result["review"] = read_json(target).get("review")
    write_json(target, result)
    return result


def numbered_messages(dialogue):
    """the messages in the order of writing; their position (from 1) is the number Claude refers to"""
    analysis = read_json(postmortem_file_of(dialogue, "game"))
    return [message for message in analysis["messages"] if message["text"].strip()]


def build_context(dialogue):
    messages = [dict(message, text=" ".join(message["text"].split())) for message in numbered_messages(dialogue)]
    limit = next((limit for limit in TEXT_LIMITS
                  if sum(min(len(message["text"]), limit) for message in messages) <= MAX_CHARACTERS), TEXT_LIMITS[-1])

    def short(text):
        return text if len(text) <= limit else text[:limit] + " …"

    def planets(changes):
        turns = {}
        for change in changes:
            turns.setdefault(change["turn"], []).append("%s (P%d)" % (change["planet"], change["planetId"]))
        return turns

    return {
        **{key: dialogue[key] for key in ("gameName", "gameId", "username", "race", "outcome", "winners", "turns",
                                          "alliances", "deaths")},
        "partners": [dict(found, planetsWon=planets(found["planetsWon"]), planetsLost=planets(found["planetsLost"]))
                     for found in dialogue["partners"]],
        "messages": [{"nr": number, "turn": message["turn"], "dir": message["direction"],
                      "with": sorted(set(message["recipients"])), "text": short(message["text"])}
                     for number, message in enumerate(messages, 1)],
    }


def save_review(dialogue, review):
    """stores the review; the message numbers become message ids, turn is that of the last message, where the
    finding shows. Findings without a valid message are
    dropped, because nobody could check them. Returns the number of findings kept."""
    messages = numbered_messages(dialogue)
    findings = []
    for finding in review["findings"]:
        chosen = [messages[number - 1] for number in sorted(set(finding["messages"])) if 1 <= number <= len(messages)]
        if chosen:
            findings.append(dict(finding, turn=chosen[-1]["turn"], messages=[message["id"] for message in chosen]))
    findings.sort(key=lambda finding: (finding["turn"], CONFIDENCES.index(finding["confidence"])))
    path = file_of(dialogue)
    content = read_json(path)
    content["review"] = {"summary": review["summary"], "findings": findings,
                         "written": datetime.now().isoformat(timespec="seconds")}
    write_json(path, content)
    return len(findings)


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    parser.add_argument("game", type=int)
    parser.add_argument("slot", type=int)
    parser.add_argument("username", nargs="?")
    args = parser.parse_args()
    dialogue = create(args.game, args.slot, args.username)
    print(json.dumps({key: dialogue[key] for key in ("username", "race", "outcome", "messages", "partners")}
                     | {"contextCharacters": len(json.dumps(build_context(dialogue), ensure_ascii=False))},
                     ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
