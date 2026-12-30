"""Points and titles of a Victory Score game, from game/loadinfo and game/loadscores.

Points: planets, starbases, planets with many colonists, and a bonus for each title held in that turn.
Each title belongs to one player at a time (https://help.planets.nu/win-conditions).
"""
from occupancy import RACES

VICTORY_SCORE = 8
# numbers in "victorybonuses" of the scores, in the order of the documentation
TITLES = {1: "Tech Accumulator", 2: "Biggest Stockpile", 3: "Widest Reach", 4: "Greatest Warrior", 5: "Happy Beings"}


def titles_of(score):
    return [int(number) for number in str(score.get("victorybonuses") or "").split(",") if number.strip()]


def victory_score(info, scores, occupancy):
    """None if the game has another win condition; scores as in game/loadscores"""
    if info["game"].get("wincondition") != VICTORY_SCORE:
        return None
    settings = info.get("settings") or {}
    needed = settings.get("victoryscorepointsneededsolo") or 0

    def person(slot, turn):
        race = occupancy.race(slot, turn)
        return {"slot": slot, "username": occupancy.label(slot, turn),
                "race": "%s (%d)" % (race, RACES.index(race)) if race else "?"}

    players, titles, held = {}, [], {}
    for score in sorted(scores, key=lambda score: (score["turn"], score["ownerid"])):
        turn, slot = score["turn"], score["ownerid"]
        players.setdefault(slot, []).append({"turn": turn, "points": score.get("victoryscore") or 0})
        for number in titles_of(score):
            who = person(slot, turn)
            span = held.get(number)
            if span and span["to"] == turn - 1 and (span["slot"], span["username"]) == (slot, who["username"]):
                span["to"] = turn
            else:
                held[number] = dict(who, title=TITLES.get(number, "Titel %d" % number), **{"from": turn, "to": turn})
                titles.append(held[number])
    result = []
    for slot, curve in players.items():
        peak = max(curve, key=lambda point: point["points"])
        result.append(dict(person(slot, curve[-1]["turn"]), points=curve[-1]["points"],
                           peakPoints=peak["points"], peakTurn=peak["turn"], curve=curve))
    return {
        "needed": needed, "neededTwo": needed + (settings.get("victoryscorepointsneededally") or 0),
        "pointsPerTitle": settings.get("victoryscorepointsperbonus") or 0,
        "players": sorted(result, key=lambda player: -player["points"]),
        "titles": sorted(titles, key=lambda span: (span["from"], span["title"]))}
