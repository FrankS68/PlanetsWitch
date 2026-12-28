"""Reads and writes the player dossiers (deep player analyses) for the answers of Aletheia.

tools/dossier_run.py uses it to work on one dossier; the commands are for a look by hand.

  python3 -I tools/dossier.py todo [--max 3]
      dossiers that need work, most urgent first: outdated answers or notes (new games came in
      since they were written), then open questions. Prints JSON.
  python3 -I tools/dossier.py context <username> [--max-messages 250]
      everything needed to answer: the open/outdated questions, the profile per game, the strategy
      quotes and the player's messages (shortened) from the game files. Prints JSON.
  python3 -I tools/dossier.py write <username> < answers.json
      answers.json: {"answers": {"<questionId>": "<text>", ...}, "notes": ["<paragraph>", ...]}
      ("notes" optional). Sets answered = today and dataSince = the dossier's dataSince, replaces
      older answers to the same question and keeps everything else in the file.

Questions: data/analysis/deep-questions.json (maintained by Frank on /vertiefung-fragen, only read
here). Dossiers: data/analysis/player-<name>-deep.json, refreshed daily by the app.
"""
import argparse
import json
import re
import sys
from datetime import date
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from occupancy import slot_file  # noqa: E402

ANALYSIS_DIR = Path(__file__).resolve().parent.parent / "data" / "analysis"
TEXT_LIMIT = 240
MAX_MESSAGES = 250


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def dossier_path(username):
    return ANALYSIS_DIR / ("player-%s-deep.json" % re.sub(r"[^a-z0-9_-]+", "_", username.lower()))


def questions():
    path = ANALYSIS_DIR / "deep-questions.json"
    if not path.exists():
        return []
    return [q for q in load(path)["questions"] if q.get("kind") == "aletheia" and q.get("active", True)]


def pending(dossier, open_questions):
    """questions of the dossier without a current answer, as (question, state)"""
    answers = {answer["questionId"]: answer for answer in dossier.get("answers", [])}
    result = []
    for question in open_questions:
        answer = answers.get(question["id"])
        if answer is None:
            result.append((question, "open"))
        elif answer.get("dataSince") != dossier.get("dataSince"):
            result.append((question, "outdated"))
    return result


def notes_state(dossier):
    if not dossier.get("notes"):
        return "missing"
    return "current" if dossier.get("notesDataSince") == dossier.get("dataSince") else "outdated"


def find_work():
    """dossiers that need work, most urgent first"""
    open_questions = questions()
    work = []
    for path in sorted(ANALYSIS_DIR.glob("player-*-deep.json")):
        dossier = load(path)
        todo_questions = pending(dossier, open_questions)
        notes = notes_state(dossier)
        if not todo_questions and notes == "current":
            continue
        outdated = notes == "outdated" or any(state == "outdated" for _, state in todo_questions)
        work.append({"username": dossier["username"], "dataSince": dossier.get("dataSince"),
                     "notes": notes, "open": [q["id"] for q, state in todo_questions if state == "open"],
                     "outdated": [q["id"] for q, state in todo_questions if state == "outdated"],
                     "_priority": (0 if outdated else 1, dossier.get("dataSince") or "")})
    work.sort(key=lambda entry: entry["_priority"])
    for entry in work:
        del entry["_priority"]
    return work


def todo(args):
    work = find_work()
    print(json.dumps({"dossiersNeedingWork": len(work), "next": work[:args.max]}, ensure_ascii=False, indent=1))


def short(text):
    text = " ".join(text.split())
    return text if len(text) <= TEXT_LIMIT else text[:TEXT_LIMIT] + " …"


def build_context(username, max_messages=MAX_MESSAGES, everything=False):
    """what is needed to answer; everything: all active questions and the notes, also current ones"""
    dossier = load(dossier_path(username))
    state_of_notes = "renew" if everything else notes_state(dossier)
    todo_questions = [(q, "renew") for q in questions()] if everything else pending(dossier, questions())
    player_file = dossier_path(username).with_name(dossier_path(username).name.replace("-deep.json", ".json"))
    account_id = load(player_file)["accountId"]
    messages = []
    for game in dossier["games"]:
        path = slot_file(ANALYSIS_DIR, "game", game["gameId"], game["slot"], dossier["username"], account_id, load)
        if not path.exists():
            continue
        for message in load(path)["messages"]:
            if not message["text"].strip():
                continue
            messages.append({"game": game["gameId"], "turn": message["turn"],
                             "dir": message["direction"],
                             "with": message["recipients"] if message["direction"] == "out" else [message["username"]],
                             "text": short(message["text"])})
    own = [m for m in messages if m["dir"] == "out"]
    others = [m for m in messages if m["dir"] == "in"]
    # both sides of the conversation: up to 60 % own messages, more if few came in; longest first,
    # because the short ones ("ok", "thanks") say least
    own_count = max(max_messages * 6 // 10, max_messages - len(others))
    chosen = sorted(own, key=lambda m: -len(m["text"]))[:own_count]
    chosen += sorted(others, key=lambda m: -len(m["text"]))[:max_messages - len(chosen)]
    chosen.sort(key=lambda m: (m["game"], m["turn"]))
    return {
        "username": dossier["username"], "dataSince": dossier.get("dataSince"),
        # notes to be rewritten stay out, otherwise their wording and mistakes are taken over
        "notes": {"state": state_of_notes,
                  "current": dossier.get("notes", []) if state_of_notes == "current" else []},
        "questions": [{"id": q["id"], "text": q["text"], "state": state} for q, state in todo_questions],
        "games": [{key: game[key] for key in ("gameId", "gameName", "race", "outcome", "players",
                                              "communication", "behaviour")} for game in dossier["games"]],
        "strategyQuotes": [{key: quote[key] for key in ("gameId", "turn", "direction", "with", "keywords")}
                           | {"text": short(quote["text"])} for quote in dossier.get("strategyQuotes", [])[:30]],
        "messages": {"own": len(own), "incoming": len(others), "shown": len(chosen), "list": chosen},
    }


def context(args):
    print(json.dumps(build_context(args.username, args.max_messages), ensure_ascii=False, indent=1))


def save(username, given):
    """stores {"answers": {id: text}, "notes": [...]} in the dossier and returns a summary"""
    path = dossier_path(username)
    dossier = load(path)
    known = {q["id"] for q in questions()}
    today = date.today().isoformat()
    answers = {answer["questionId"]: answer for answer in dossier.get("answers", [])}
    unknown = []
    for question_id, text in given.get("answers", {}).items():
        if question_id not in known:
            unknown.append(question_id)
            continue
        answers[question_id] = {"questionId": question_id, "text": text.strip(), "answered": today,
                                "dataSince": dossier.get("dataSince")}
    dossier["answers"] = list(answers.values())
    if given.get("notes"):
        dossier["notes"] = [paragraph.strip() for paragraph in given["notes"] if paragraph.strip()]
        dossier["notesDataSince"] = dossier.get("dataSince")
    temp = path.with_suffix(".tmp")
    temp.write_text(json.dumps(dossier, ensure_ascii=False, indent=1), encoding="utf-8")
    temp.replace(path)
    return {"written": str(path), "answers": len(given.get("answers", {})) - len(unknown),
                      "unknownQuestions": unknown, "notes": bool(given.get("notes")),
                      "stillPending": [q["id"] for q, _ in pending(dossier, questions())]}


def write(args):
    print(json.dumps(save(args.username, json.load(sys.stdin)), ensure_ascii=False))


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stdin.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    todo_parser = commands.add_parser("todo")
    todo_parser.add_argument("--max", type=int, default=3)
    context_parser = commands.add_parser("context")
    context_parser.add_argument("username")
    context_parser.add_argument("--max-messages", type=int, default=MAX_MESSAGES)
    write_parser = commands.add_parser("write")
    write_parser.add_argument("username")
    args = parser.parse_args()
    {"todo": todo, "context": context, "write": write}[args.command](args)


if __name__ == "__main__":
    main()
