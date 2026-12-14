"""Helper for Aletheia to answer the questions of the player dossiers (deep player analyses).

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

ANALYSIS_DIR = Path(__file__).resolve().parent.parent / "data" / "analysis"
TEXT_LIMIT = 240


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


def todo(args):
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
    work.sort(key=lambda entry: entry.pop("_priority"))
    print(json.dumps({"dossiersNeedingWork": len(work), "next": work[:args.max]}, ensure_ascii=False, indent=1))


def short(text):
    text = " ".join(text.split())
    return text if len(text) <= TEXT_LIMIT else text[:TEXT_LIMIT] + " …"


def context(args):
    dossier = load(dossier_path(args.username))
    todo_questions = pending(dossier, questions())
    messages = []
    for game in dossier["games"]:
        path = ANALYSIS_DIR / ("game%d-slot%d.json" % (game["gameId"], game["slot"]))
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
    # all of the player's own messages first, the incoming ones fill up the rest
    chosen = own[:args.max_messages] + others[:max(0, args.max_messages - len(own))]
    chosen.sort(key=lambda m: (m["game"], m["turn"]))
    print(json.dumps({
        "username": dossier["username"], "dataSince": dossier.get("dataSince"),
        "notes": {"state": notes_state(dossier), "current": dossier.get("notes", [])},
        "questions": [{"id": q["id"], "text": q["text"], "state": state} for q, state in todo_questions],
        "games": [{key: game[key] for key in ("gameId", "gameName", "race", "outcome", "players",
                                              "communication", "behaviour")} for game in dossier["games"]],
        "strategyQuotes": [{key: quote[key] for key in ("gameId", "turn", "direction", "with", "keywords")}
                           | {"text": short(quote["text"])} for quote in dossier.get("strategyQuotes", [])[:30]],
        "messages": {"own": len(own), "incoming": len(others), "shown": len(chosen), "list": chosen},
    }, ensure_ascii=False, indent=1))


def write(args):
    path = dossier_path(args.username)
    dossier = load(path)
    given = json.load(sys.stdin)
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
    print(json.dumps({"written": str(path), "answers": len(given.get("answers", {})) - len(unknown),
                      "unknownQuestions": unknown, "notes": bool(given.get("notes")),
                      "stillPending": [q["id"] for q, _ in pending(dossier, questions())]}, ensure_ascii=False))


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stdin.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    todo_parser = commands.add_parser("todo")
    todo_parser.add_argument("--max", type=int, default=3)
    context_parser = commands.add_parser("context")
    context_parser.add_argument("username")
    context_parser.add_argument("--max-messages", type=int, default=250)
    write_parser = commands.add_parser("write")
    write_parser.add_argument("username")
    args = parser.parse_args()
    {"todo": todo, "context": context, "write": write}[args.command](args)


if __name__ == "__main__":
    main()
