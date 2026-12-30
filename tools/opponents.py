"""How the main opponents of a player worked in a finished game, and who stood together with whom.

Used by tools/postmortem.py. The turns of all slots are public once a game is finished, so the
opponents' own turns show what the player could not see: their diplomatic status with each other,
their fleets, their other fronts and their messages.
"""
import re
from collections import Counter

from ship_trades import by_partner

# "relationto" and "relationfrom" of the turn files
RELATIONS = {-1: "blockiert", 0: "keine", 1: "Botschafter", 2: "sichere Passage", 3: "geteilte Aufklärung",
             4: "volle Allianz"}
# from here on two players do not shoot at each other any more; an ambassador means nothing yet
PARTNERS = 2
MAX_OPPONENTS = 3
MAX_MESSAGES = 60
TEXT_LIMIT = 260
# how players call the races in their messages
NICKNAMES = {
    1: r"feds?|federation|solar", 2: r"li[sz]ards?|li[sz]zies?", 3: r"birds?|birdm[ae]n|romulans?", 4: r"fur(?:y|ies)|fascists?|klingons?",
    5: r"privateers?|privs?|pirates?", 6: r"(?:cy)?borgs?", 7: r"crystals?|crystallines?|tholians?", 8: r"evil empire|empire|EE",
    9: r"robots?|robotics?|cylons?", 10: r"rebels?|rebellen", 11: r"colon(?:y|ies|ial|ials)|missing colonies", 12: r"horwasps?|wasps?"}


def stretch(turn):
    start = (turn - 1) // 10 * 10 + 1
    return "Zug %d-%d" % (start, start + 9)


def main_opponents(ranked):
    """the opponents with whom there was a real fight"""
    return [found for found in ranked
            if found["planetsLost"] + found["planetsWon"] + found["shipsLost"] + found["shipsDestroyed"] or found["battles"] >= 3][:MAX_OPPONENTS]


def partner_spans(changes):
    """from the changes of the diplomatic status the times in which both sides had granted PARTNERS or more:
    {"slot", "steps": [{"turn", "level"}], "end"}; end is None if it lasted until the end"""
    levels = {name: level for level, name in RELATIONS.items()}
    status, open_spans, spans = {}, {}, []
    for change in sorted(changes, key=lambda change: change["turn"]):
        sides = status.setdefault(change["slot"], {"own": 0, "other": 0})
        sides[change["side"]] = levels.get(change["after"], 0)
        level, turn, span = min(sides.values()), change["turn"], open_spans.get(change["slot"])
        if level < PARTNERS:
            if span:
                span["end"] = turn
                del open_spans[change["slot"]]
        elif not span:
            open_spans[change["slot"]] = {"slot": change["slot"], "steps": [{"turn": turn, "level": RELATIONS[level]}], "end": None}
            spans.append(open_spans[change["slot"]])
        elif span["steps"][-1]["turn"] == turn:
            span["steps"][-1]["level"] = RELATIONS[level]
        elif span["steps"][-1]["level"] != RELATIONS[level]:
            span["steps"].append({"turn": turn, "level": RELATIONS[level]})
    return spans


def partnerships(slot, observers, occupancy, attacks):
    """all partnerships of the player (slot) and of the opponents, each pair once

    observers: slot -> list of observers; attacks: events {"turn", "opponent"} against the player.
    "attackers" are those of the two who fought the player while the partnership lasted."""
    found = {}
    for number, seen in observers.items():
        for observer in seen:
            for span in partner_spans(observer.relation_changes):
                pair, start = tuple(sorted((number, span["slot"]))), span["steps"][0]["turn"]
                if (pair, start) in found:
                    continue
                found[pair, start] = {
                    "players": [occupancy.label(member, start + 1) for member in (number, span["slot"])],
                    "own": slot in pair, "steps": span["steps"], "end": span["end"],
                    "attackers": [occupancy.label(member, start + 1) for member in (number, span["slot"])
                                  if member != slot and any(
                                      attack["opponent"] == member and start <= attack["turn"] <= (span["end"] or attack["turn"])
                                      # a planet that goes to the player's own partner was rather handed over
                                      and not (slot in pair and "planetId" in attack)
                                      for attack in attacks)]}
    return sorted(found.values(), key=lambda span: (span["steps"][0]["turn"], span["players"]))


def profile(opponent, observer, analysis, player, occupancy, hulls_met):
    """how one opponent worked, seen from the opponent's own turns, condensed for Claude"""
    last = analysis["economy"][-1]["turn"] if analysis["economy"] else 0
    fronts = {}

    def front(event):
        name = occupancy.label(event["opponent"], event["turn"])
        return fronts.setdefault(name, {"first": event["turn"], "last": event["turn"], "battles": 0, "planetsTaken": 0, "planetsLost": 0})

    for key, events in (("battles", observer.battles), ("", observer.planet_changes)):
        for event in events:
            if event["opponent"]:
                found = front(event)
                found[key or ("planetsTaken" if event["won"] else "planetsLost")] += 1
                found["first"], found["last"] = min(found["first"], event["turn"]), max(found["last"], event["turn"])
    # the opponent does not always see whose planet it was, the player always knows who has it now
    if player in fronts:
        fronts[player].update(battles=opponent["battles"], planetsTaken=opponent["planetsLost"], planetsLost=opponent["planetsWon"])
    built = [build for build in analysis["builds"] if build["origin"] == "gebaut"]
    captured = Counter(build["hull"] for build in analysis["builds"] if build["origin"] == "übernommen")
    return {
        "username": opponent["username"], "race": opponent["race"],
        "firstWarshipTurn": analysis["milestones"]["firstWarshipTurn"],
        "economy": [{key: point[key] for key in ("turn", "planets", "clans", "megacredits", "warships", "freighters", "starbases")}
                    for point in analysis["economy"] if point["turn"] % 10 == 0 or point["turn"] == last],
        "warshipsBuilt": dict(Counter(build["hull"] for build in built if build["warship"]).most_common(6)),
        "freightersBuilt": sum(1 for build in built if not build["warship"]),
        "shipsTakenOver": dict(captured.most_common(5)),
        "shipsHandedOver": by_partner(analysis["trades"]),
        "shipsLost": len(observer.losses),
        "messages": message_counts(analysis["messages"], player),
        "shipsUsedAgainstPlayer": dict(hulls_met.most_common(5)),
        "fronts": dict(sorted(fronts.items(), key=lambda item: -(item[1]["battles"] + item[1]["planetsTaken"]))[:6]),
    }


def message_counts(messages, player):
    """how many messages an opponent exchanged; messages_between passes on only a part of those with others"""
    counts = {key: {"sent": 0, "received": 0} for key in ("withPlayer", "withOthers")}
    for message in messages:
        if message["text"].strip():
            # recipients of a received message is its sender
            who = "withPlayer" if player in message["recipients"] else "withOthers"
            counts[who]["sent" if message["direction"] == "out" else "received"] += 1
    return counts


def messages_between(sources, player, race_id, attackers):
    """what the opponents wrote to each other and to third players: first the messages that name the player,
    then those between two opponents who both fought the player

    sources: (username, analysis) per opponent; attackers: usernames"""
    names = re.compile(r"\b(?:%s)\b" % "|".join(filter(None, (re.escape(player), NICKNAMES.get(race_id)))), re.IGNORECASE)
    found = {}
    for username, analysis in sources:
        for message in analysis["messages"]:
            text = " ".join(message["text"].split())
            outgoing = message["direction"] == "out"
            others = [name for name in message["recipients"] if name != player] if outgoing else [message["username"]]
            if not text or not others or others == [player]:
                continue
            sender, recipients = (username, others) if outgoing else (message["username"], [username])
            entry = found.setdefault((message["turn"], sender, text), {
                "turn": message["turn"], "from": sender, "to": [], "about": bool(names.search(text)), "text": text})
            entry["to"] = sorted(set(entry["to"]) | set(recipients))
    chosen = sorted((entry for entry in found.values()
                     if entry["about"] or (entry["from"] in attackers and attackers & set(entry["to"]))),
                    key=lambda entry: (not entry["about"], -len(entry["text"])))[:MAX_MESSAGES]
    return [dict(entry, text=around(entry["text"], names)) for entry in sorted(chosen, key=lambda entry: entry["turn"])]


def around(text, names):
    """the part of a long message in which the player is named"""
    if len(text) <= TEXT_LIMIT:
        return text
    hit = names.search(text)
    start = max(0, min(hit.start() - TEXT_LIMIT // 2, len(text) - TEXT_LIMIT)) if hit else 0
    return "%s%s%s" % ("… " if start else "", text[start:start + TEXT_LIMIT], " …" if start + TEXT_LIMIT < len(text) else "")


def pressure(battles, losses, planet_changes, occupancy):
    """per ten turns who fought the player and what that cost; several names in one stretch: several fronts"""
    found = {}
    for key, events in (("battles", battles), ("shipsLost", [loss for loss in losses if loss["cause"].startswith("im Kampf")]),
                        ("planetsLost", [change for change in planet_changes if not change["won"]])):
        for event in sorted(events, key=lambda event: event["turn"]):
            if event["opponent"]:
                found.setdefault(stretch(event["turn"]), {}).setdefault(
                    occupancy.label(event["opponent"], event["turn"]), Counter())[key] += 1
    return {key: found[key] for key in sorted(found, key=lambda key: int(key.split()[1].split("-")[0]))}
