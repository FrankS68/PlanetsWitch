"""Deeper analysis of one planets.nu player: communication and play style in the last games.

Loads the player's own turn files of the last finished games via game/loadturn (public for
finished games, ~1 MB per turn, nothing is stored on disk) and runs the slot analysis of
game_analysis.py on them. Writes
- data/analysis/game<id>-slot<slot>.json per game (same format as the archive analysis,
  so the "Spielanalyse" tab can show it); existing files are kept unless --force
- data/analysis/player-<username>-deep.json with the profile over all games: communication
  (initiative, answers, partners, message length), play style (first warship, hulls, tax,
  tech, captures) and candidate quotes about strategy from the messages.
  "notes" (paragraphs written by Aletheia about communication, behaviour, strategies) and
  "answers" (Aletheia's answers to the questions in data/analysis/deep-questions.json) are
  kept when the file is rewritten. "dataSince" changes only when the set of games changes;
  an answer whose "dataSince" differs from it is outdated.
The Vaadin player analysis shows it in its tab "Vertiefung", the questions page /vertiefung-fragen.
The app reruns it daily for every player that has a deep analysis (DeepAnalysisJob); games
analysed before are read from their game file, so only new games are loaded.

Usage: python -I tools/player_deep_analysis.py <username> [--games 10] [--force]
"""
import argparse
import json
import re
import sys
import time
import urllib.error
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from game_analysis import analyse_slot  # noqa: E402
from player_analysis import OUTPUT_DIR, RACES, api, slot_usernames  # noqa: E402

PREFETCH = 4
# words that point to plans, deals and strategy in a message (English and German)
STRATEGY_WORDS = [
    "alliance", "ally", "allies", "allied", "war", "attack", "peace", "nap", "non-aggression", "non aggression",
    "border", "plan", "strategy", "target", "together", "defend", "deal", "trade", "cloak", "minefield",
    "mines", "fleet", "invade", "kill", "eliminate", "coordinate", "joint", "partner", "betray", "truce",
    "ceasefire", "intel", "enemy", "threat", "surrender", "share", "split", "sector", "front", "priority",
    "bündnis", "krieg", "angriff", "frieden", "grenze", "gemeinsam", "hilfe", "flotte", "feind", "verbündet",
]
STRATEGY_PATTERN = re.compile(r"\b(%s)\b" % "|".join(re.escape(word) for word in STRATEGY_WORDS), re.IGNORECASE)
MAX_QUOTES = 60


class TurnLoader:
    """loads the turns of one slot in order, a few turns ahead in parallel threads"""

    def __init__(self, game_id, slot, turns, pool):
        self.game_id, self.slot, self.turns, self.pool = game_id, slot, list(turns), pool
        self.futures = {}

    def fetch(self, turn):
        for attempt in range(3):
            try:
                data = api("game/loadturn", gameid=self.game_id, turn=turn, playerid=self.slot)
                if not data.get("success", True) or "rst" not in data:
                    raise IOError("turn %d of game %d: %s" % (turn, self.game_id, data.get("error")))
                return data["rst"]
            except (urllib.error.URLError, IOError, ValueError):
                if attempt == 2:
                    raise
                time.sleep(2 + 3 * attempt)

    def __call__(self, slot, turn):
        index = self.turns.index(turn)
        for ahead in self.turns[index:index + PREFETCH]:
            if ahead not in self.futures:
                self.futures[ahead] = self.pool.submit(self.fetch, ahead)
        return self.futures.pop(turn).result()


def words(text):
    return len(text.split())


def communication(game, analysis):
    messages = analysis["messages"]
    out = [m for m in messages if m["direction"] == "out"]
    incoming = [m for m in messages if m["direction"] == "in"]
    # a message to more than two players is a broadcast; it counts as written, not as personal contact
    personal_out = [m for m in out if len(m["recipients"]) <= 2]
    first_out, first_in = {}, {}
    for message in personal_out:
        for name in message["recipients"]:
            first_out.setdefault(name, message["turn"])
    for message in incoming:
        first_in.setdefault(message["username"], message["turn"])
    recipients = Counter(name for m in out for name in m["recipients"])
    return {
        "sent": len(out),
        "received": len(incoming),
        "contactsWritten": len(first_out),
        "otherPlayers": max(game["players"] - 1, 0),
        "firstOwnMessageTurn": analysis["milestones"]["firstOwnMessageTurn"],
        # personal contacts where the player wrote before the other one (same turn does not count)
        "initiated": sum(1 for name, turn in first_out.items() if turn < first_in.get(name, 10 ** 6)),
        "contacts": len(set(first_out) | set(first_in)),
        # share of the players who wrote to him that got a personal answer
        "answeredShare": round(len(set(first_in) & set(first_out)) / len(first_in), 2) if first_in else None,
        "wordsPerMessage": round(sum(words(m["text"]) for m in out) / len(out), 1) if out else 0,
        "broadcasts": sum(1 for m in out if len(m["recipients"]) > 2),
        "sentEarly": sum(1 for m in out if m["turn"] <= 10),
        "topRecipients": [{"username": name, "messages": count} for name, count in recipients.most_common(3)],
    }


def first_turn(tech, area, level=10):
    return next((change["turn"] for change in tech if change[area] >= level), None)


def behaviour(analysis):
    economy = {turn["turn"]: turn for turn in analysis["economy"]}
    built = [b for b in analysis["builds"] if b["origin"] == "gebaut"]
    hulls = Counter(b["hull"] for b in built if b["warship"])

    def at(turn, key):
        point = economy.get(turn)
        return point[key] if point else None

    milestones = analysis["milestones"]
    return {
        "firstWarshipTurn": milestones["firstWarshipTurn"],
        "firstWarship": milestones["firstWarship"],
        "freightersBeforeFirstWarship": milestones["freightersBeforeFirstWarship"],
        "warshipsBuilt": sum(1 for b in built if b["warship"]),
        "freightersBuilt": sum(1 for b in built if not b["warship"]),
        "captured": sum(1 for b in analysis["builds"] if b["origin"] == "übernommen"),
        "topHulls": [{"hull": hull, "count": count} for hull, count in hulls.most_common(3)],
        "taxAt20": at(20, "colonistTaxAvg"),
        "planetsAt30": at(30, "planets"),
        "starbasesAt30": at(30, "starbases"),
        "factoriesAt30": at(30, "factories"),
        "hullTech10Turn": first_turn(analysis["tech"], "hull"),
        "engineTech10Turn": first_turn(analysis["tech"], "engine"),
        "beamTech10Turn": first_turn(analysis["tech"], "beam"),
        "torpedoTech10Turn": first_turn(analysis["tech"], "torpedo"),
    }


def strategy_quotes(game, analysis):
    quotes = []
    for message in analysis["messages"]:
        hits = sorted({hit.lower() for hit in STRATEGY_PATTERN.findall(message["text"])})
        if len(hits) >= 2 or (hits and words(message["text"]) >= 40):
            quotes.append({
                "gameId": game["gameId"], "gameName": game["gameName"].strip(), "turn": message["turn"],
                "direction": message["direction"], "with": message["recipients"] if message["direction"] == "out"
                else [message["username"]], "keywords": hits, "text": message["text"]})
    return quotes


def analyse_game(game, username, pool, force):
    target = OUTPUT_DIR / ("game%d-slot%d.json" % (game["gameId"], game["slot"]))
    if target.exists() and not force:
        return json.loads(target.read_text(encoding="utf-8"))
    info = api("game/loadinfo", gameid=game["gameId"])
    names = slot_usernames(info["events"])
    names.setdefault(game["slot"], username)
    races = {player["id"]: RACES[player["raceid"]] for player in info["players"] if player["raceid"] < len(RACES)}
    turns = list(range(max(game["turnJoined"], 1), game["lastAliveTurn"] + 1))
    loader = TurnLoader(game["gameId"], game["slot"], turns, pool)
    last_players = {game["slot"]: {"finishrank": game["finishRank"]}}
    analysis = analyse_slot(loader, game["gameId"], game["slot"], turns, names, races, last_players)
    analysis["username"] = username
    target.write_text(json.dumps(analysis, ensure_ascii=False, indent=1), encoding="utf-8")
    return analysis


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("username")
    parser.add_argument("--games", type=int, default=10)
    parser.add_argument("--force", action="store_true", help="reload games already analysed")
    args = parser.parse_args()
    base_file = OUTPUT_DIR / ("player-%s.json" % re.sub(r"[^a-z0-9_-]+", "_", args.username.lower()))
    if not base_file.exists():
        raise SystemExit("run tools/player_analysis.py %s first (%s missing)" % (args.username, base_file))
    player = json.loads(base_file.read_text(encoding="utf-8"))
    games = [game for game in player["games"] if game["slot"]][:args.games]

    results, quotes = [], []
    with ThreadPoolExecutor(PREFETCH) as pool:
        for game in games:
            started = time.time()
            analysis = analyse_game(game, player["username"], pool, args.force)
            results.append({
                "gameId": game["gameId"], "gameName": game["gameName"].strip(), "slot": game["slot"],
                "race": game["race"], "outcome": game["outcome"], "category": game["category"],
                "players": game["players"], "turnsAnalysed": len(analysis["economy"]),
                "communication": communication(game, analysis), "behaviour": behaviour(analysis)})
            quotes.extend(strategy_quotes(game, analysis))
            print("game %d: %d turns in %.0f s" % (game["gameId"], len(analysis["economy"]), time.time() - started),
                  file=sys.stderr)
    # own messages first, then the ones with most strategy words
    quotes.sort(key=lambda quote: (quote["direction"] != "out", -len(quote["keywords"]), quote["gameId"], quote["turn"]))

    now = datetime.now().isoformat(timespec="seconds")
    result = {
        "username": player["username"],
        "generated": now,
        # when the set of analysed games last changed; answers written before are outdated
        "dataSince": now,
        "games": results,
        "strategyQuotes": quotes[:MAX_QUOTES],
        "strategyQuotesTotal": len(quotes),
    }
    target = OUTPUT_DIR / base_file.name.replace(".json", "-deep.json")
    if target.exists():
        old = json.loads(target.read_text(encoding="utf-8"))
        if [game["gameId"] for game in old.get("games", [])] == [game["gameId"] for game in results]:
            result["dataSince"] = old.get("dataSince", old.get("generated", now))
        # what Aletheia wrote (notes, answers to the questions) survives a refresh of the numbers
        result["notes"] = old.get("notes", [])
        result["answers"] = old.get("answers", [])
        if "notesDataSince" in old:
            result["notesDataSince"] = old["notesDataSince"]
    target.write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")
    print(json.dumps({"written": str(target), "games": [
        {"gameId": game["gameId"], "turns": game["turnsAnalysed"], "sent": game["communication"]["sent"],
         "received": game["communication"]["received"]} for game in results],
        "strategyQuotes": len(quotes)}, ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
