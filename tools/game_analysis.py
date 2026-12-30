"""Analyses the history zips in data/games for the top officers who played in them.

For every slot played by a top officer (Officer nodes in Neo4j) it writes
data/analysis/game<gameid>-slot<slot>.json with
- economy: per turn planets, clans, mines, factories, defense, money, minerals, ships
- tech: tech level changes of the own starbases
- builds: every ship that appeared in the player's fleet, with its equipment
- trades: ships handed over or captured, with the other player (tools/ship_trades.py)
- victory: points and titles of all players in a Victory Score game (tools/victory_score.py), else null
- contacts / messages: the player's diplomacy and messages with the other players; a slot whose
  player changed appears once per player (tools/occupancy.py)
- milestones: a few key figures of the opening
The Vaadin view "Spielanalyse" (/analysis) shows these files.

Usage: python -I tools/game_analysis.py [--force] [--slot N] [zip ...]
  without zips all archives in data/games are analysed; existing results are kept
  unless --force is given. --slot analyses all players of that slot instead of the top officers.
"""
import argparse
import html
import json
import re
import sys
import zipfile
from datetime import datetime
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from occupancy import RACES, Occupancy, slot_file  # noqa: E402
from player_analysis import api  # noqa: E402
from ship_trades import changes_of_owner  # noqa: E402
from topofficer_changes import neo4j_password, query  # noqa: E402
from victory_score import victory_score  # noqa: E402

TURN_FILE = re.compile(r"player(\d+)-turn(\d+)\.trn")
# message types of planets.nu (see "messagetype" in the turn files)
PLAYER_MESSAGE_TYPES = {0, 17}
DIPLOMACY_TYPE = 18
OPENING_TURNS = (10, 20, 30, 40)


def load_turn(archive, slot, turn):
    raw = archive.read("player%d-turn%d.trn" % (slot, turn))
    text = raw.decode("utf-8")
    try:
        data = json.loads(text)
    except ValueError:
        # turn 0 of old games has empty lists written as "scores": ] instead of [];
        # some turn files contain a second JSON object right after the first: keep the first
        text = re.sub(r'(":\s*)\]', r"\1[]", text)
        data = json.JSONDecoder().raw_decode(text)[0]
    return data.get("rst", data)


def message_text(body):
    text = re.sub(r"<br\s*/?>", "\n", body or "", flags=re.IGNORECASE)
    return html.unescape(re.sub(r"<[^>]+>", "", text)).strip()


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def analyse_slot(load, game_id, slot, username, turns, occupancy, finish_rank):
    """load(slot, turn) returns the turn data ("rst"), from an archive or from the API;
    turns are those in which username played the slot"""
    me_name = username
    economy, tech, builds, trades, messages = [], [], [], [], []
    ships_before, turn_before = {}, None
    contacts = {}
    known_ships, last_tech, seen_messages = set(), {}, set()
    game_name = None

    def name_at(other, turn):
        stay = occupancy.present(other, turn)
        return stay["username"] if stay else occupancy.label(other, turn)

    def contact(other, turn):
        name = name_at(other, turn)
        return contacts.setdefault((other, name), {
            "slot": other, "username": name, "race": occupancy.race(other, turn),
            "firstMessageTurn": None, "sent": 0, "received": 0,
            "ambassadorSentTurn": None, "ambassadorReceivedTurn": None})

    for turn in turns:
        if turn == 0:
            continue
        data = load(slot, turn)
        game_name = game_name or data["game"]["name"]
        hulls = {h["id"]: h for h in data["hulls"]}
        engines = {e["id"]: e["name"] for e in data["engines"]}
        beams = {b["id"]: b["name"] for b in data["beams"]}
        torpedos = {t["id"]: t["name"] for t in data["torpedos"]}
        planets = [p for p in data["planets"] if p["ownerid"] == slot]
        planet_ids = {p["id"] for p in planets}
        starbases = [b for b in data["starbases"] if b["planetid"] in planet_ids]
        starbase_positions = {(p["x"], p["y"]) for p in planets if any(b["planetid"] == p["id"] for b in starbases)}
        ships = [s for s in data["ships"] if s["ownerid"] == slot]

        def total(key):
            return sum(max(p.get(key) or 0, 0) for p in planets)

        def is_warship(ship):
            return bool(ship["beams"] or ship["torps"] or ship["bays"] or hulls.get(ship["hullid"], {}).get("beams"))

        warships = [s for s in ships if is_warship(s)]
        economy.append({
            "turn": turn, "planets": len(planets), "clans": total("clans"), "mines": total("mines"),
            "factories": total("factories"), "defense": total("defense"),
            "megacredits": total("megacredits"), "supplies": total("supplies"),
            "neutronium": total("neutronium"), "duranium": total("duranium"),
            "tritanium": total("tritanium"), "molybdenum": total("molybdenum"),
            "colonistTaxAvg": round(sum(p["colonisttaxrate"] for p in planets) / len(planets), 1) if planets else 0,
            "ships": len(ships), "warships": len(warships), "freighters": len(ships) - len(warships),
            "starbases": len(starbases)})

        for base in starbases:
            levels = (base["hulltechlevel"], base["enginetechlevel"], base["beamtechlevel"], base["torptechlevel"])
            if last_tech.get(base["id"]) != levels:
                tech.append({"turn": turn, "starbaseId": base["id"], "planetId": base["planetid"],
                             "hull": levels[0], "engine": levels[1], "beam": levels[2], "torpedo": levels[3]})
                last_tech[base["id"]] = levels

        seen = {s["id"]: s for s in data["ships"]}
        received = set()
        if turn_before == turn - 1:
            reports = [(message.get("headline") or "", message_text(message.get("body")))
                       for message in data.get("messages", []) if message["turn"] == turn]
            fought = {battle[side]["objectid"] for battle in data.get("vcrs", []) if battle["turn"] == turn
                      # battletype 1: the right side is a planet
                      for side in (("left",) if battle["battletype"] == 1 else ("left", "right"))}
            for change in changes_of_owner(slot, ships_before, seen, reports, fought):
                ship, other = change["ship"], change["slot"]
                if other is None and change["username"]:
                    other = next((number for number in occupancy.stays
                                  if occupancy.label(number, turn).lower() == change["username"].lower()), None)
                race = occupancy.race(other, turn) if other else ""
                if change["direction"] == "in":
                    received.add(ship["id"])
                trades.append({
                    "turn": turn, "shipId": ship["id"], "name": ship["name"],
                    "hull": hulls.get(ship["hullid"], {}).get("name", "?"), "engine": engines.get(ship["engineid"], ""),
                    "warship": is_warship(ship), "direction": change["direction"], "kind": change["kind"],
                    "slot": other or 0, "username": occupancy.label(other, turn) if other else change["username"] or "?",
                    "race": "%s (%d)" % (race, RACES.index(race)) if race else "?"})
        ships_before, turn_before = seen, turn

        for ship in ships:
            if ship["id"] in known_ships:
                continue
            known_ships.add(ship["id"])
            hull = hulls.get(ship["hullid"], {})
            builds.append({
                "turn": turn, "shipId": ship["id"], "name": ship["name"], "hull": hull.get("name", "?"),
                "engine": engines.get(ship["engineid"], ""),
                "beams": ship["beams"], "beam": beams.get(ship["beamid"], "") if ship["beams"] else "",
                "launchers": ship["torps"], "torpedo": torpedos.get(ship["torpedoid"], "") if ship["torps"] else "",
                "bays": ship["bays"], "warship": ship in warships,
                # ships appearing away from a starbase were captured or given, not built
                "origin": "start" if turn == 1 else (
                    "gebaut" if (ship["x"], ship["y"]) in starbase_positions and ship["id"] not in received else "übernommen")})

        for message in data.get("mymessages", []):
            if message["id"] in seen_messages or message["turn"] < turns[0]:
                # the latter belong to a predecessor on the slot
                continue
            seen_messages.add(message["id"])
            mtype = message.get("messagetype")
            if mtype == DIPLOMACY_TYPE:
                # ownerid receives the ambassador of target
                if message["ownerid"] == slot:
                    entry = contact(message["target"], message["turn"])
                    entry["ambassadorReceivedTurn"] = entry["ambassadorReceivedTurn"] or message["turn"]
                else:
                    entry = contact(message["ownerid"], message["turn"])
                    entry["ambassadorSentTurn"] = entry["ambassadorSentTurn"] or message["turn"]
                continue
            if mtype not in PLAYER_MESSAGE_TYPES:
                continue
            outgoing = me_name.lower() in message.get("headline", "").lower()
            other = message["target"] if message["ownerid"] == slot else message["ownerid"]
            # type 17: ownerid is the recipient, type 0: ownerid is the sender
            received = message["ownerid"] == slot or (mtype == 0 and message["target"] == slot)
            if other == slot or not (received or outgoing):
                # the latter were written by the predecessor in the turn of the change
                continue
            entry = contact(other, message["turn"])
            entry["sent" if outgoing else "received"] += 1
            entry["firstMessageTurn"] = entry["firstMessageTurn"] or message["turn"]
            messages.append({"id": message["id"], "turn": message["turn"], "direction": "out" if outgoing else "in",
                             "slot": other, "username": name_at(other, message["turn"]),
                             "text": message_text(message.get("body"))})

    # one message to several players is stored once per recipient; the ids grow in the order of writing
    grouped = {}
    for message in sorted(messages, key=lambda m: (m["turn"], m["id"])):
        key = (message["turn"], message["direction"], message["text"])
        if key in grouped:
            grouped[key]["recipients"].append(message["username"])
        else:
            grouped[key] = dict(message, recipients=[message["username"]])
    messages = list(grouped.values())

    first_warship = next((b for b in builds if b["warship"] and b["origin"] == "gebaut"), None)
    by_turn = {e["turn"]: e for e in economy}
    milestones = {
        "firstWarshipTurn": first_warship["turn"] if first_warship else None,
        "firstWarship": first_warship and "%s (%s)" % (first_warship["hull"], first_warship["engine"]),
        "freightersBeforeFirstWarship": sum(1 for b in builds if b["origin"] == "gebaut" and not b["warship"]
                                            and (not first_warship or b["turn"] <= first_warship["turn"])),
        "firstOwnMessageTurn": next((m["turn"] for m in messages if m["direction"] == "out"), None),
        "contactsWritten": sum(1 for c in contacts.values() if c["sent"]),
        "opening": {str(t): by_turn[t] for t in OPENING_TURNS if t in by_turn},
    }
    return {
        "gameId": game_id, "gameName": game_name, "slot": slot, "username": me_name,
        "race": occupancy.race(slot, turns[-1]), "turns": max(turns),
        "finishRank": finish_rank, "generated": datetime.now().isoformat(timespec="seconds"),
        "milestones": milestones, "economy": economy, "tech": tech, "builds": builds, "trades": trades,
        "contacts": sorted(contacts.values(), key=lambda c: c["slot"]), "messages": messages,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("zips", nargs="*")
    parser.add_argument("--force", action="store_true")
    parser.add_argument("--slot", type=int)
    parser.add_argument("--credentials", default="planets-credentials.properties")
    parser.add_argument("--out", default="data/analysis")
    args = parser.parse_args()

    officers = set()
    if args.slot is None:
        password = neo4j_password(args.credentials)
        officers = {row["name"] for row in query(password, "MATCH (o:Officer) RETURN DISTINCT toLower(o.username) AS name")}
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    zips = [Path(z) for z in args.zips] or sorted(Path("data/games").glob("game*.zip"))
    written = []
    for path in zips:
        game_id = int(re.search(r"(\d+)", path.stem).group(1))
        with zipfile.ZipFile(path) as archive:
            slot_turns = {}
            for name in archive.namelist():
                match = TURN_FILE.fullmatch(name)
                if match:
                    slot_turns.setdefault(int(match.group(1)), set()).add(int(match.group(2)))
            info = api("game/loadinfo", gameid=game_id)
            occupancy = Occupancy(info, api)
            victory = victory_score(info, api("game/loadscores", gameid=game_id)["scores"], occupancy)
            ranks = {player["id"]: player.get("finishrank") for player in info["players"]}
            players = {(stay["slot"], stay["username"], stay["accountId"]) for stay in occupancy.all_played()
                       if stay["slot"] in slot_turns
                       and (stay["slot"] == args.slot if args.slot else stay["username"].lower() in officers)}
            for slot, username, account_id in sorted(players):
                target = slot_file(out_dir, "game", game_id, slot, username, account_id, read_json)
                if target.exists() and not args.force:
                    continue
                stays = occupancy.of_player(slot, username)
                turns = [turn for turn in sorted(slot_turns[slot])
                         if any(max(stay["from"], 1) <= turn <= stay["to"] for stay in stays)]
                if not turns:
                    continue
                # the rank belongs to whoever had the slot at the end
                rank = ranks.get(slot) if stays[-1] is occupancy.played(slot)[-1] else None
                result = analyse_slot(lambda s, t: load_turn(archive, s, t), game_id, slot, username, turns, occupancy, rank)
                result["victory"] = victory
                target.write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")
                written.append({"file": str(target), "game": game_id, "slot": slot, "username": username})
    print(json.dumps({"written": written, "officerSlotsFound": len(written)}, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
