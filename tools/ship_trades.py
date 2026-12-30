"""Ships that changed hands between the analysed player and somebody else.

A ship is given away with the friendly code "gs" + slot ("give ship"). Captured and surrendered ships
are named in the messages of the turn, so what changes hands without such a message was handed over.
Checked against the turns of all slots (4 games, 20 turns each, 2026-12-30): both sides always saw the
ship before and after it was handed over, and no other change of owner went without a message.
The number of a lost ship is given to a new one later, sometimes to one with the same hull; that is no trade.
"""
import re

GIVEN, CAPTURED = "übergeben", "gekapert"
# further than any ship gets in one turn (a hyperjump is about 350 light years)
MAX_DISTANCE = 400


def was_captured(number, messages):
    """messages: (headline, text) of the turn"""
    ship = r"ID#%d\b" % number
    taken = re.compile(r"captured the (?:ship:|[^\n]*? ship) [^\n]*?%s|%s has been captured by|%s has surrendered to" % (ship, ship, ship))
    return any(taken.search(text) or (re.search(ship + r"\s*$", headline) and text.startswith("We have been boarded"))
               for headline, text in messages)


def former_commander(number, messages):
    """who had a captured ship, if a message says so"""
    for _, text in messages:
        match = re.search(r"captured the [^\n]*? ship [^\n]*?ID#%d formerly under the command of ([^\n]+?)\.?\s*(?:\n|$)" % number, text)
        if match:
            return match.group(1).strip()
    return None


def gives_to(code):
    """the slot a friendly code gives the ship to: gs1 to gs9, then gsa for 10 and so on; None if it does not"""
    match = re.fullmatch(r"gs([1-9a-z])", (code or "").lower())
    return int(match.group(1), 36) if match else None


def same_ship(before, now):
    if before["hullid"] != now["hullid"]:
        return False
    # 0 or less: not visible for this player
    if before["engineid"] > 0 and now["engineid"] > 0 and before["engineid"] != now["engineid"]:
        return False
    return (before["x"] - now["x"]) ** 2 + (before["y"] - now["y"]) ** 2 <= MAX_DISTANCE ** 2


def changes_of_owner(slot, before, now, messages, fought=()):
    """what the player (slot) got from others and lost to others between two turns

    before, now: ships by number; messages: (headline, text) of the turn now; fought: numbers of the ships
    that fought in that turn. Returns {"ship", "direction": "in"/"out", "slot": the other one, "kind", "username"}.
    A captured ship may not have been visible before: then slot is None and username comes from the message, if it is there."""
    found = []
    for number, ship in now.items():
        old = before.get(number)
        if ship["ownerid"] == slot and (not old or not old["ownerid"] or old["ownerid"] != slot and not same_ship(old, ship)):
            if was_captured(number, messages):
                found.append({"ship": ship, "direction": "in", "slot": None, "kind": CAPTURED,
                              "username": former_commander(number, messages)})
            continue
        if not old or old["ownerid"] == ship["ownerid"] or slot not in (old["ownerid"], ship["ownerid"]) \
                or not old["ownerid"] or not ship["ownerid"] or not same_ship(old, ship):
            continue
        if was_captured(number, messages):
            kind = CAPTURED
        elif gives_to(old["friendlycode"]) == ship["ownerid"]:
            kind = GIVEN
        else:
            kind = CAPTURED if number in fought else GIVEN
        incoming = ship["ownerid"] == slot
        found.append({"ship": ship if incoming else old, "direction": "in" if incoming else "out",
                      "slot": old["ownerid"] if incoming else ship["ownerid"], "kind": kind, "username": None})
    return found


def by_partner(trades):
    """what was handed over, per partner, condensed for Claude"""
    partners = {}
    for trade in trades:
        if trade["kind"] == GIVEN:
            partner = partners.setdefault(trade["username"], {"race": trade["race"], "given": [], "received": []})
            partner["received" if trade["direction"] == "in" else "given"].append(
                "Zug %d: %s" % (trade["turn"], trade["hull"]))
    return partners
