"""Post mortem of one player in one finished game: what happened, when it turned and why.

Reads all turns of the slot via game/loadturn (public for finished games, ~1 MB per turn, nothing
of it is stored) and writes data/analysis/postmortem-game<id>-slot<slot>.json with
- the outcome, alliances and eliminations (from player_analysis.py)
- losses: every ship that left the fleet, with cause and opponent; planetChanges: planets won and lost
- opponents: per opponent battles, ships and planets lost to and taken from them
- partnerships: who had granted whom safe passage or more, for the player and the main opponents; the
  opponents' own turns are read for that (tools/opponents.py), up to three opponents, so four slots in all
- swings: the stretches with the biggest gains and losses of planets and warships
- scores: the curves of the player, the winners and the main opponents
- "text": the assessment by Claude (written by tools/dossier_run.py), kept when the file is rewritten
It also writes the game analysis (game<id>-slot<slot>.json) if there is none yet or if it has no trades yet.
Trades and Victory Score come from there too (tools/ship_trades.py, tools/victory_score.py).
Slots can change hands (tools/occupancy.py): the post mortem covers the turns of one player, and
opponents are the players who had the other slot in that turn.

Usage: python -I tools/postmortem.py <gameId> <slot> [username]
  without username the last player of the slot
  numbers only; "dossier_run.py postmortem <gameId> <slot> [username]" adds the text
"""
import argparse
import json
import re
import sys
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from game_analysis import analyse_slot, message_text, read_json  # noqa: E402
from occupancy import RACES, Occupancy, slot_file  # noqa: E402
from opponents import (RELATIONS, main_opponents, messages_between, partnerships, pressure, profile,  # noqa: E402
                       stretch)
from player_analysis import OUTPUT_DIR, analyse_game, api  # noqa: E402
from player_deep_analysis import PREFETCH, TurnLoader  # noqa: E402
from ship_trades import by_partner  # noqa: E402
from victory_score import victory_score  # noqa: E402

FINISHED = 3
BATTLE_MESSAGE, MINE_MESSAGE = 6, 16
SWING_TURNS = 8
KILL = re.compile(r"ID#(\d+) has destroyed the .+? ID#(\d+) under the command of")
MINE_HIT = re.compile(r"ID#(\d+) has struck a (WEB )?mine", re.IGNORECASE)
TEXT_LIMIT = 260
MAX_MESSAGES = 120


def file_of(post, prefix):
    """prefix is "postmortem-game" or "game" (the game analysis)"""
    return slot_file(OUTPUT_DIR, prefix, post["gameId"], post["slot"], post["username"], post["accountId"], read_json)


def write_json(path, content):
    temp = path.with_suffix(".tmp")
    temp.write_text(json.dumps(content, ensure_ascii=False, indent=1), encoding="utf-8")
    temp.replace(path)


class Observer:
    """hands the turns through to the slot analysis and notes what changed from turn to turn"""

    def __init__(self, loader, slot):
        self.loader, self.slot = loader, slot
        self.ships, self.owners, self.last_turn = None, None, None
        self.losses, self.planet_changes, self.battles, self.kills = [], [], [], []
        self.mine_hits = Counter()
        self.relations, self.relation_changes = {}, []

    def __call__(self, slot, turn):
        data = self.loader(slot, turn)
        self.observe(turn, data)
        return data

    def observe(self, turn, data):
        slot = self.slot
        self.observe_relations(turn, data)
        if self.last_turn != turn - 1:
            # the player was away for a while: what happened meanwhile is not theirs
            self.ships, self.owners = None, None
        self.last_turn = turn
        hulls = {hull["id"]: hull["name"] for hull in data["hulls"]}
        seen = {ship["id"]: ship for ship in data["ships"]}
        ships = {number: ship for number, ship in seen.items() if ship["ownerid"] == slot}
        owners = {planet["id"]: planet["ownerid"] for planet in data["planets"]}
        names = {planet["id"]: planet["name"] for planet in data["planets"]}

        # battles this turn: opponent of each own ship or planet, and of each foreign ship met
        fought, met = {}, {}
        for battle in data.get("vcrs", []):
            if battle["turn"] != turn or slot not in (battle["leftownerid"], battle["rightownerid"]):
                continue
            own, other = ("left", "right") if battle["leftownerid"] == slot else ("right", "left")
            opponent = battle[other + "ownerid"]
            # battletype 1: the right side is a planet
            own_planet = battle["battletype"] == 1 and own == "right"
            if not own_planet:
                fought[battle[own]["objectid"]] = opponent
            if not (battle["battletype"] == 1 and other == "right"):
                met[battle[other]["objectid"]] = opponent
            # planets have no hull
            self.battles.append({"turn": turn, "opponent": opponent, "hull": hulls.get(battle[other]["hullid"], "")})

        mined = set()
        for message in data.get("messages", []):
            if message["turn"] != turn:
                continue
            text = message_text(message.get("body"))
            if message["messagetype"] == MINE_MESSAGE:
                hit = MINE_HIT.search(text)
                if hit and self.ships and int(hit.group(1)) in self.ships:
                    mined.add(int(hit.group(1)))
            elif message["messagetype"] == BATTLE_MESSAGE:
                kill = KILL.search(text)
                if kill and int(kill.group(2)) in met and int(kill.group(2)) not in ships:
                    entry = {"turn": turn, "shipId": int(kill.group(2)), "opponent": met[int(kill.group(2))]}
                    if entry not in self.kills:
                        self.kills.append(entry)
        self.mine_hits[turn] = len(mined)

        if self.ships is not None:
            for number, ship in self.ships.items():
                if number in ships and ships[number]["hullid"] == ship["hullid"]:
                    continue
                now = seen.get(number)
                if now and now["ownerid"] not in (0, slot) and now["hullid"] == ship["hullid"]:
                    cause = "im Kampf gekapert" if number in fought else "abgegeben oder gekapert"
                    opponent = now["ownerid"]
                elif number in fought:
                    cause, opponent = "im Kampf verloren", fought[number]
                elif number in mined:
                    cause, opponent = "auf Mine gelaufen", None
                else:
                    cause, opponent = "ohne Kampf verschwunden", None
                self.losses.append({
                    "turn": turn, "shipId": number, "hull": hulls.get(ship["hullid"], "?"),
                    "warship": bool(ship["beams"] or ship["torps"] or ship["bays"]),
                    "cause": cause, "opponent": opponent})
            for planet, owner in owners.items():
                before = self.owners.get(planet, 0)
                if before != owner and slot in (before, owner):
                    self.planet_changes.append({
                        "turn": turn, "planetId": planet, "planet": names[planet],
                        "won": owner == slot, "opponent": (before if owner == slot else owner) or None})
        self.ships, self.owners = ships, owners

    def observe_relations(self, turn, data):
        """notes the changes of the diplomatic status"""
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


def swings(curve, key, minimum):
    """the biggest non-overlapping gains and losses within SWING_TURNS turns"""
    by_turn = {point["turn"]: point[key] for point in curve}
    steps = [(by_turn[turn] - by_turn[turn - SWING_TURNS], turn - SWING_TURNS, turn)
             for turn in by_turn if turn - SWING_TURNS in by_turn]
    found = []
    for direction, count in ((-1, 3), (1, 2)):
        chosen = []
        for change, start, end in sorted(steps, key=lambda step: (step[0] * -direction, step[2])):
            if change * direction < minimum or len(chosen) == count:
                break
            if all(end <= other["from"] or start >= other["to"] for other in chosen):
                chosen.append({"value": key, "from": start, "to": end, "before": by_turn[start],
                               "after": by_turn[end], "change": change})
        found += chosen
    return sorted(found, key=lambda swing: swing["from"])


def observe_slot(game_id, slot, username, occupancy, last_turn, finish_rank=None):
    """loads all turns the player had the slot; returns the observer, the slot analysis and the turns"""
    stays = occupancy.of_player(slot, username)
    turns = [turn for turn in range(1, last_turn + 1) if any(stay["from"] <= turn <= stay["to"] for stay in stays)]
    with ThreadPoolExecutor(PREFETCH) as pool:
        observer = Observer(TurnLoader(game_id, slot, turns, pool), slot)
        analysis = analyse_slot(observer, game_id, slot, username, turns, occupancy, finish_rank)
    return observer, analysis, turns


def read_slot(game_id, slot, username):
    """loads all turns the player had the slot in a finished game;
    returns the observer, the slot analysis, the game (player_analysis.py), who played, the occupancy and the turns"""
    info = api("game/loadinfo", gameid=game_id)
    if not info.get("game"):
        raise ValueError("Spiel %d nicht gefunden" % game_id)
    if info["game"]["status"] != FINISHED:
        raise ValueError("Das Spiel ist noch nicht beendet, seine Züge sind gesperrt")
    occupancy = Occupancy(info, api)
    stays = occupancy.of_player(slot, username)
    if not stays:
        raise ValueError("%s hat auf Slot %d keinen Zug gespielt" % (username or "Ein bekannter Spieler", slot))
    username, account_id = stays[-1]["username"], stays[-1]["accountId"]
    history = api("account/history", accountid=account_id)["history"]
    # who came back can have several entries for the game
    entry = max((entry for entry in history if entry["gameid"] == game_id), key=lambda entry: entry["turnjoined"], default=None)
    if entry is None:
        raise ValueError("Spiel %d fehlt in der Historie von %s" % (game_id, username))
    entry = dict(entry, turnjoined=stays[0]["from"])
    game = analyse_game(entry, username)
    if game["slot"] != slot:
        raise ValueError("%s spielte auf Slot %s, nicht auf Slot %d" % (username, game["slot"], slot))

    observer, analysis, turns = observe_slot(game_id, slot, username, occupancy, game["lastAliveTurn"], game["finishRank"])
    analysis["victory"] = victory_score(info, api("game/loadscores", gameid=game_id)["scores"], occupancy)
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)
    player = {"gameId": game_id, "slot": slot, "username": username, "accountId": account_id}
    return observer, analysis, game, player, occupancy, turns


def study_opponents(observer, ranked, player, occupancy, last_turn):
    """reads the turns of the main opponents; returns the partnerships for the file and what only Claude gets"""
    slot, attackers = player["slot"], main_opponents(ranked)
    seen, sources, profiles = {slot: [observer]}, [], []
    for opponent in attackers:
        number, name = opponent["slot"], opponent["username"]
        if not occupancy.of_player(number, name):
            # nobody played the slot
            continue
        other, analysis, turns = observe_slot(player["gameId"], number, name, occupancy, last_turn)
        if not turns:
            continue
        seen.setdefault(number, []).append(other)
        sources.append((name, analysis))
        profiles.append(profile(opponent, other, analysis, player["username"], occupancy, Counter(
            battle["hull"] for battle in observer.battles
            if battle["hull"] and battle["opponent"] == number and occupancy.label(number, battle["turn"]) == name)))
    attacks = observer.battles + [change for change in observer.planet_changes if change["opponent"] and not change["won"]]
    race = occupancy.race(slot, last_turn)
    return partnerships(slot, seen, occupancy, attacks), {
        "opponentProfiles": profiles,
        "pressure": pressure(observer.battles, observer.losses, observer.planet_changes, occupancy),
        "opponentMessages": messages_between(sources, player["username"], RACES.index(race) if race else None,
                                             {found["username"] for found in attackers})}


def create(game_id, slot, username=None):
    """computes and stores the numbers; returns the post mortem, with "evidence" about the opponents that is not stored"""
    observer, analysis, game, result, occupancy, turns = read_slot(game_id, slot, username)
    game_file = file_of(result, "game")
    if not game_file.exists() or "trades" not in read_json(game_file):
        write_json(game_file, analysis)

    def person(number, turn):
        race = occupancy.race(number, turn)
        return {"slot": number, "username": occupancy.label(number, turn),
                "race": "%s (%d)" % (race, RACES.index(race)) if race else "?"}

    opponents = {}

    def count(number, key, turn, amount=1):
        if number:
            who = person(number, turn)
            found = opponents.setdefault((number, who["username"]), dict(
                who, battles=0, firstBattleTurn=None, shipsLost=0, shipsDestroyed=0, planetsLost=0, planetsWon=0))
            found[key] += amount
            if key == "battles" and found["firstBattleTurn"] is None:
                found["firstBattleTurn"] = turn

    for battle in observer.battles:
        count(battle["opponent"], "battles", battle["turn"])
    for kill in observer.kills:
        count(kill["opponent"], "shipsDestroyed", kill["turn"])
    for loss in observer.losses:
        if loss["cause"].startswith("im Kampf"):
            count(loss["opponent"], "shipsLost", loss["turn"])
    for change in observer.planet_changes:
        count(change["opponent"], "planetsWon" if change["won"] else "planetsLost", change["turn"])
    ranked = sorted(opponents.values(), key=lambda found: -(found["battles"] + 3 * (found["planetsLost"] + found["planetsWon"])))

    winners = {name.lower().strip() for name in game["winners"]}

    def is_winner(number):
        return any(stay["end"] is None and stay["username"].lower() in winners for stay in occupancy.played(number))

    compared = [slot] + [number for number in sorted(occupancy.stays) if number != slot and is_winner(number)]
    compared += [number for number in dict.fromkeys(found["slot"] for found in ranked) if number not in compared][:2]
    scores = {number: [] for number in compared}
    for score in sorted(api("game/loadscores", gameid=game_id)["scores"], key=lambda score: score["turn"]):
        if score["ownerid"] in scores:
            scores[score["ownerid"]].append({
                "turn": score["turn"], "planets": score["planets"], "warships": score["capitalships"],
                "starbases": score["starbases"], "military": score["militaryscore"]})

    # the messages of the turn tell whether a ship that changed hands was given away or captured
    handed = {(trade["turn"], trade["shipId"]): trade["kind"] for trade in analysis["trades"] if trade["direction"] == "out"}
    for loss in observer.losses:
        if loss["cause"] == "abgegeben oder gekapert":
            loss["cause"] = handed.get((loss["turn"], loss["shipId"]), loss["cause"])
    for item in observer.losses + observer.planet_changes:
        item["opponentName"] = occupancy.label(item["opponent"], item["turn"]) if item["opponent"] else ""
    found_partnerships, evidence = study_opponents(observer, ranked, result, occupancy, turns[-1])
    played = [point for point in game["curve"] if turns[0] <= point["turn"] <= turns[-1]]
    result |= {
        "gameName": game["gameName"].strip(), "gameType": game["gameType"],
        "race": person(slot, turns[-1])["race"], "occupants": occupancy.describe(slot), "outcome": game["outcome"], "category": game["category"],
        "winners": [name.strip() for name in game["winners"]], "players": game["players"], "turns": game["turns"],
        "turnJoined": game["turnJoined"], "lastTurn": game["lastAliveTurn"], "turnsMissed": game["turnsMissed"],
        "generated": datetime.now().isoformat(timespec="seconds"),
        "peakPlanets": game["peakPlanets"], "peakPlanetsTurn": game["peakPlanetsTurn"],
        "alliances": game["alliances"], "deaths": game["deaths"],
        "mineHits": sum(observer.mine_hits.values()),
        "opponents": ranked, "losses": observer.losses, "planetChanges": observer.planet_changes,
        "partnerships": found_partnerships,
        "swings": swings(played, "planets", 3) + swings(played, "capitalShips", 3),
        "scores": [dict(person(number, game["turns"]), username=occupancy.describe(number)[-1]["username"],
                        winner=is_winner(number), occupants=occupancy.describe(number), curve=curve)
                   for number, curve in scores.items()],
    }
    target = file_of(result, "postmortem-game")
    if target.exists():
        result["text"] = json.loads(target.read_text(encoding="utf-8")).get("text")
    write_json(target, result)
    return result | {"evidence": evidence}


def short(text):
    text = " ".join(text.split())
    return text if len(text) <= TEXT_LIMIT else text[:TEXT_LIMIT] + " …"


def victory_context(victory, last):
    """points and titles; nothing in games with another win condition"""
    if not victory:
        return {}
    return {"victoryScore": {
        **{key: victory[key] for key in ("needed", "neededTwo", "pointsPerTitle", "titles")},
        "players": [dict(player, curve=[point for point in player["curve"] if point["turn"] % 10 == 0 or point["turn"] == last])
                    for player in victory["players"]]}}


def build_context(post):
    """what Claude needs for the assessment, condensed to stretches of ten turns"""
    analysis = read_json(file_of(post, "game"))
    first, last = max(post["turnJoined"], 1), post["lastTurn"]

    def grouped(entries, label):
        groups = {}
        for item in entries:
            groups.setdefault(stretch(item["turn"]), Counter())[label(item)] += 1
        return {key: dict(counter.most_common(8)) for key, counter in groups.items()}

    messages = [message for message in analysis["messages"] if message["text"].strip()]
    chosen = sorted(messages, key=lambda message: -len(message["text"]))[:MAX_MESSAGES]
    sample = {turn for turn in range(first, last + 1) if turn % 5 == 0} | {first, last}
    return {
        **{key: post[key] for key in (
            "gameName", "gameId", "gameType", "username", "race", "outcome", "winners", "players", "turns", "turnJoined", "occupants",
            "lastTurn", "turnsMissed", "peakPlanets", "peakPlanetsTurn", "alliances", "deaths", "mineHits", "opponents",
            "partnerships", "swings")},
        **post["evidence"],
        "shipsHandedOver": by_partner(analysis["trades"]),
        **victory_context(analysis["victory"], last),
        "milestones": {key: value for key, value in analysis["milestones"].items() if key != "opening"},
        "economy": [{key: value for key, value in point.items() if key != "ships"}
                    for point in analysis["economy"] if point["turn"] in sample],
        "comparison": [{"username": player["username"], "race": player["race"], "winner": player["winner"], "occupants": player["occupants"],
                        "curve": [point for point in player["curve"] if point["turn"] % 10 == 0 or point["turn"] == last]}
                       for player in post["scores"]],
        "built": grouped([build for build in analysis["builds"] if build["origin"] == "gebaut"],
                         lambda build: "%s%s" % (build["hull"], "" if build["warship"] else " (Frachter)")),
        "shipLosses": grouped(post["losses"], lambda loss: "%s, %s%s" % (
            loss["hull"], loss["cause"], ": " + loss["opponentName"] if loss["opponentName"] else "")),
        "planetChanges": grouped(post["planetChanges"], lambda change: "%s%s" % (
            "gewonnen" if change["won"] else "verloren",
            " (%s)" % change["opponentName"] if change["opponentName"] else " (kein Gegner sichtbar)")),
        "messages": {"total": len(messages), "shown": len(chosen), "list": [
            {"turn": message["turn"], "dir": message["direction"],
             "with": message["recipients"] if message["direction"] == "out" else [message["username"]],
             "text": short(message["text"])}
            for message in sorted(chosen, key=lambda message: message["turn"])]},
    }


def save_text(post, text):
    path = file_of(post, "postmortem-game")
    content = read_json(path)
    content["text"] = dict(text, written=datetime.now().isoformat(timespec="seconds"))
    write_json(path, content)


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    parser.add_argument("game", type=int)
    parser.add_argument("slot", type=int)
    parser.add_argument("username", nargs="?")
    args = parser.parse_args()
    post = create(args.game, args.slot, args.username)
    print(json.dumps({key: post[key] for key in ("username", "race", "outcome", "opponents", "swings", "mineHits")}
                     | {"losses": len(post["losses"]), "planetChanges": len(post["planetChanges"]),
                        "contextCharacters": len(json.dumps(build_context(post), ensure_ascii=False))},
                     ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
