"""Who played which slot of a game, and when.

A slot can have several players one after the other: somebody resigns or is dropped and somebody
else takes over; some come back later. game/loadinfo lists every join, resignation, drop and
elimination with slot, account and turn. Compared with the account ids in game/loadscores this
was right for all but 17 of 82,500 score rows (71 games, 2026-12-23).

A stay runs from turn "from" to turn "to". A change in turn T shows in the scores and reports of
turn T+1 for the first time, because those are the result of the orders given in turn T.
"""
import re

JOINED, SLOT_DEAD, RESIGNED, DROPPED = 3, 7, 8, 10
ENDS = {RESIGNED: "aufgegeben", DROPPED: "entfernt", SLOT_DEAD: "ausgeschieden"}
REPLACED = "abgelöst"
RACES = ["", "Solar Federation", "Lizard Alliance", "Empire of the Birds", "Hordes of Fury",
         "Privateer Bands", "Cyborg", "Crystal Confederation", "Evil Empire",
         "Robotic Imperium", "Rebel Confederation", "Missing Colonies of Man", "Horwasp Plague"]
# names of older games
RACE_IDS = {name: number for number, name in enumerate(RACES) if name} | {"Fascist Empire": 4}
# teams "have joined", without race
JOIN_TEXT = re.compile(r"(.+?) ha(?:s|ve) joined the game in slot (\d+)(?: as (?:The )?(.+?)\.?$)?")


class Occupancy:
    """the stays of all slots: dicts with slot, accountId, username, raceId, from, to, end

    end is None if the player stayed until the end (or still plays); "to" is the last turn then."""

    def __init__(self, info, api=None):
        """api(path, **parameters) is asked for the names of team members who are no longer in the game"""
        last_turn = info["game"]["turn"]
        players = {player["id"]: player for player in info["players"]}
        current = {player["accountid"]: player["username"] for player in info["players"]
                   if player["accountid"] and player["username"] not in ("dead", "open", "")}
        self.stays = {}
        unnamed = []
        for event in sorted(info["events"], key=lambda event: (event["turn"], event["id"])):
            kind, slot, turn = event["eventtype"], event["playerid"], event["turn"]
            if kind != JOINED and kind not in ENDS:
                continue
            match = JOIN_TEXT.match(event["description"]) if kind == JOINED else None
            if not slot:
                # the oldest games name the slot only in the text, and only when somebody joins
                slot = int(match.group(2)) if match else next(
                    (stay["slot"] for stays in self.stays.values() for stay in stays[-1:]
                     if stay["accountId"] == event["accountid"] and stay["end"] is None), None)
                if slot is None:
                    continue
            stays = self.stays.setdefault(slot, [])
            last = stays[-1] if stays else None
            if kind in ENDS:
                if last and last["end"] is None:
                    last.update(to=turn, end=ENDS[kind])
                continue
            if not match:
                continue
            if last and last["accountId"] == event["accountid"] and (last["end"] is None or last["to"] == turn):
                # left and came back within one turn
                last.update(to=last_turn, end=None)
                continue
            if last and last["end"] is None:
                last.update(to=turn, end=REPLACED)
            team = " have joined " in event["description"]
            stays.append({
                "slot": slot, "accountId": event["accountid"],
                "username": (current.get(event["accountid"], match.group(1)) if team else match.group(1)).strip(),
                "raceId": RACE_IDS.get(match.group(3)) or players.get(slot, {}).get("raceid", 0),
                "from": turn, "to": last_turn, "end": None})
            if team and event["accountid"] not in current:
                unnamed.append(stays[-1])
        if api and info["game"]["status"] == 3:
            self.name_team_members(unnamed, info["game"]["id"], api)

    def name_team_members(self, unnamed, game_id, api):
        """the events only know the team, the turn files the player"""
        for turn in sorted({stay["from"] for stay in unnamed}):
            stays = [stay for stay in unnamed if stay["from"] == turn]
            turn_file = api("game/loadturn", gameid=game_id, turn=turn + 1, playerid=stays[0]["slot"])
            names = {player["accountid"]: player["username"] for player in turn_file.get("rst", {}).get("players", [])}
            for stay in stays:
                stay["username"] = names.get(stay["accountId"], stay["username"]).strip()

    def played(self, slot):
        """the stays in which the player gave orders for at least one turn"""
        return [stay for stay in self.stays.get(slot, []) if stay["end"] is None or stay["to"] > stay["from"]]

    def all_played(self):
        return [stay for slot in sorted(self.stays) for stay in self.played(slot)]

    def reported(self, slot, turn):
        """whose orders led to the scores and reports of this turn; None if the slot was vacant

        An eliminated player keeps what is left of the slot."""
        for stay in reversed(self.played(slot)):
            if stay["from"] < max(turn, 2):
                return stay if stay["end"] in (None, ENDS[SLOT_DEAD]) or turn <= stay["to"] else None
        return None

    def present(self, slot, turn):
        """who sat on the slot during this turn, e.g. to read and write messages"""
        for stay in reversed(self.played(slot)):
            if stay["from"] <= turn:
                return stay if stay["end"] in (None, ENDS[SLOT_DEAD]) or turn <= stay["to"] else None
        return None

    def label(self, slot, turn):
        """username for a report of this turn; says so if nobody played the slot"""
        stay = self.reported(slot, turn)
        if stay:
            return stay["username"]
        if not self.played(slot):
            return "?"
        before = [stay for stay in self.played(slot) if stay["from"] < turn]
        return "unbesetzt (zuvor %s)" % before[-1]["username"] if before else "unbesetzt"

    def race(self, slot, turn=None):
        stays = self.played(slot)
        stay = (self.reported(slot, turn) if turn is not None else None) or (stays[-1] if stays else None)
        return RACES[stay["raceId"]] if stay and 0 < stay["raceId"] < len(RACES) else ""

    def of_player(self, slot, username=None):
        """all stays of one player on the slot; without username of the last player"""
        stays = self.played(slot)
        if username is None:
            username = stays[-1]["username"] if stays else ""
        return [stay for stay in stays if stay["username"].lower() == username.lower().strip()]

    def describe(self, slot):
        """the players of the slot in short, for files and charts"""
        return [{key: stay[key] for key in ("username", "from", "to", "end")} for stay in self.played(slot)]


def slot_file(directory, prefix, game_id, slot, username, account_id, load):
    """the file with the results of this player: <prefix><game>-slot<slot>.json

    If that belongs to another player of the slot, the account id is appended."""
    plain = directory / ("%s%d-slot%d.json" % (prefix, game_id, slot))
    if not plain.exists() or load(plain).get("username", "").lower().strip() == username.lower().strip():
        return plain
    return directory / ("%s%d-slot%d-%d.json" % (prefix, game_id, slot, account_id))
