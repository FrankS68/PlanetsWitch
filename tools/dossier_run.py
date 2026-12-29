"""Works on one player dossier: refresh the numbers, let Claude answer the questions, store it.

Runs on the host (not in the container) because it needs the claude command. Every way to get a
dossier answered ends here:

  python3 -I tools/dossier_run.py run <username> [--all] [--no-refresh]
      by hand, one dossier, right now. Creates the dossier if the player has none yet.
      --all renews the current answers and notes, too.
  python3 -I tools/dossier_run.py request <username> | request-next <n>
      files a request for one player, or for the n most urgent dossiers (Aletheia's daily run)
  python3 -I tools/dossier_run.py postmortem <gameId> <slot> [username]
      by hand, the post mortem of one player in one finished game (tools/postmortem.py)
  python3 -I tools/dossier_run.py dialogue <gameId> <slot> [username]
      by hand, the review of a player's messages in one finished game (tools/dialogue.py)
  python3 -I tools/dossier_run.py work
      works off the filed requests one after the other; cron calls it every minute

The app files requests the same way (DossierRequestService): data/dossier-requests/<slug>.json
with username, all, trigger and state (waiting, running, done, failed); post mortems are
postmortem-<gameId>-<slot>-<slug>.json with kind "postmortem", gameId, slot and username, reviews of
messages the same with "dialogue" instead of "postmortem". At most DAILY_LIMIT
requests of the app are worked on per day. data/dossier-requests/runs.jsonl logs all runs.

Claude gets the data in the prompt and has no tools, so nothing in a player's message can make it
do anything; it only returns the answers as JSON (tools/dossier_prompt.md, postmortem_prompt.md,
dialogue_prompt.md).
"""
import argparse
import json
import os
import re
import subprocess
import sys
import tempfile
from datetime import datetime
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import dialogue  # noqa: E402
import postmortem  # noqa: E402
from dossier import build_context, dossier_path, find_work, save  # noqa: E402

TOOLS = Path(__file__).resolve().parent
REQUESTS = TOOLS.parent / "data" / "dossier-requests"
AGENTS = Path.home() / "agenten"
TOKEN_FILE = Path.home() / ".config" / "agenten" / "claude-oauth-token"
DEFAULT_MODEL = "claude-sonnet-5-5"
DAILY_LIMIT = 5
SCHEMA = {
    "type": "object", "additionalProperties": False, "required": ["answers", "notes"],
    "properties": {
        "answers": {"type": "array", "items": {
            "type": "object", "additionalProperties": False, "required": ["id", "text"],
            "properties": {"id": {"type": "string"}, "text": {"type": "string"}}}},
        "notes": {"type": "array", "items": {"type": "string"}}}}
PARAGRAPHS = {"type": "array", "items": {"type": "string"}}
POSTMORTEM_SCHEMA = {
    "type": "object", "additionalProperties": False,
    "required": ["summary", "developments", "opponents", "coalitions", "turningPoints", "strengths", "mistakes", "lessons"],
    "properties": {
        "developments": PARAGRAPHS,
        "opponents": {"type": "array", "items": {
            "type": "object", "additionalProperties": False, "required": ["username", "text"],
            "properties": {"username": {"type": "string"}, "text": {"type": "string"}}}},
        "coalitions": {
            "type": "object", "additionalProperties": False, "required": ["verdict", "text"],
            "properties": {"verdict": {"type": "string", "enum": ["belegt", "wahrscheinlich", "nicht erkennbar"]}, "text": PARAGRAPHS}},
        "summary": PARAGRAPHS, "strengths": PARAGRAPHS, "mistakes": PARAGRAPHS, "lessons": PARAGRAPHS,
        "turningPoints": {"type": "array", "items": {
            "type": "object", "additionalProperties": False, "required": ["turn", "title", "text"],
            "properties": {"turn": {"type": "integer"}, "title": {"type": "string"}, "text": {"type": "string"}}}}}}

DIALOGUE_SCHEMA = {
    "type": "object", "additionalProperties": False, "required": ["summary", "findings"],
    "properties": {
        "summary": PARAGRAPHS,
        "findings": {"type": "array", "items": {
            "type": "object", "additionalProperties": False,
            "required": ["kind", "player", "confidence", "title", "text", "messages"],
            "properties": {
                "kind": {"type": "string", "enum": ["Widerspruch", "Wort und Tat", "Kurswechsel", "Auffälligkeit"]},
                "player": {"type": "string"},
                "confidence": {"type": "string", "enum": list(dialogue.CONFIDENCES)},
                "title": {"type": "string"}, "text": {"type": "string"},
                "messages": {"type": "array", "items": {"type": "integer"}}}}}}}


class RunError(Exception):
    pass


def now():
    return datetime.now().isoformat(timespec="seconds")


def slug(username):
    return re.sub(r"[^a-z0-9_-]+", "_", username.lower())


def write_json(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(".tmp")
    temp.write_text(json.dumps(content, ensure_ascii=False, indent=1), encoding="utf-8")
    temp.replace(path)


def refresh(username):
    for script in ("player_analysis.py", "player_deep_analysis.py"):
        # "--" keeps a name that starts with a dash from being read as an option
        result = subprocess.run([sys.executable, "-I", str(TOOLS / script), "--", username],
                                capture_output=True, text=True, encoding="utf-8", timeout=900)
        if result.returncode:
            raise RunError("%s: %s" % (script, (result.stderr.strip().splitlines() or ["?"])[-1]))


def call_claude(prompt, env, schema):
    model_file = AGENTS / "aletheia.model"
    model = model_file.read_text().strip() if model_file.exists() else DEFAULT_MODEL
    command = ["claude", "-p", "--model", model, "--tools", "", "--strict-mcp-config", "--safe-mode",
               "--no-session-persistence", "--output-format", "json", "--json-schema", json.dumps(schema)]
    # an empty directory: no project instructions and hooks
    with tempfile.TemporaryDirectory() as directory:
        result = subprocess.run(command, input=prompt, cwd=directory, env=env, capture_output=True,
                                text=True, encoding="utf-8", timeout=900)
    try:
        return json.loads(result.stdout)
    except ValueError:
        return {"is_error": True, "result": (result.stderr or result.stdout).strip()[-300:]}


def ask_claude(context, prompt_file="dossier_prompt.md", schema=SCHEMA):
    prompt = "%s\n<dossier>\n%s\n</dossier>\n" % (
        (TOOLS / prompt_file).read_text(encoding="utf-8"), json.dumps(context, ensure_ascii=False))
    env = dict(os.environ, PATH="%s:%s" % (Path.home() / ".local" / "bin", os.environ.get("PATH", "")))
    env.pop("CLAUDECODE", None)
    reply = call_claude(prompt, env, schema)
    if reply.get("is_error") and "authenticate" in str(reply.get("result")) and TOKEN_FILE.exists():
        # same fallback as run-agent.sh when the normal login has expired
        reply = call_claude(prompt, dict(env, CLAUDE_CODE_OAUTH_TOKEN=TOKEN_FILE.read_text().strip()), schema)
    if reply.get("is_error") or not reply.get("structured_output"):
        raise RunError("Claude: %s" % (str(reply.get("result"))[:300] or "keine Antwort"))
    return reply


def run(username, everything=False, with_refresh=True, trigger="hand"):
    """one dossier from start to end; returns a summary"""
    started = datetime.now()
    entry = {"time": now(), "username": username, "trigger": trigger, "ok": False}
    try:
        if with_refresh:
            refresh(username)
        if not dossier_path(username).exists():
            raise RunError("kein Dossier für %s" % username)
        context = build_context(username, everything=everything)
        if not context["questions"] and context["notes"]["state"] == "current":
            entry.update(ok=True, answers=0, message="Alles aktuell, nichts zu tun.")
            return entry
        reply = ask_claude(context)
        asked = {question["id"] for question in context["questions"]}
        output = reply["structured_output"]
        stored = save(username, {
            "answers": {answer["id"]: answer["text"] for answer in output["answers"]
                        if answer["id"] in asked and answer["text"].strip()},
            "notes": output["notes"] if context["notes"]["state"] != "current" else []})
        entry.update(tokens(reply))
        entry.update(
            ok=not stored["stillPending"], answers=stored["answers"], notes=stored["notes"],
            message="%d Antworten%s geschrieben.%s" % (
                stored["answers"], " und Einschätzung" if stored["notes"] else "",
                " Offen blieben: %s" % ", ".join(stored["stillPending"]) if stored["stillPending"] else ""))
    except (RunError, OSError, ValueError, KeyError, subprocess.TimeoutExpired) as error:
        # no command line in the message: it would contain the whole prompt setup
        entry["message"] = "Zeitüberschreitung" if isinstance(error, subprocess.TimeoutExpired) else str(error)
    finally:
        log_run(entry, started)
    return entry


def run_postmortem(game_id, slot, username):
    """the post mortem of one player in one finished game: numbers, then the text"""
    post = postmortem.create(game_id, slot, username)
    reply = ask_claude(postmortem.build_context(post), "postmortem_prompt.md", POSTMORTEM_SCHEMA)
    postmortem.save_text(post, reply["structured_output"])
    return post["username"], reply, "Post-mortem geschrieben."


def run_dialogue(game_id, slot, username):
    """the review of one player's messages in one finished game: what happened, then the findings"""
    talk = dialogue.create(game_id, slot, username)
    if not talk["messages"]:
        raise RunError("%s hat in diesem Spiel keine Nachrichten gewechselt" % talk["username"])
    reply = ask_claude(dialogue.build_context(talk), "dialogue_prompt.md", DIALOGUE_SCHEMA)
    count = dialogue.save_review(talk, reply["structured_output"])
    return talk["username"], reply, "Dialoge bewertet, Befunde: %d." % count


GAME_RUNS = {"postmortem": run_postmortem, "dialogue": run_dialogue}


def run_game(kind, game_id, slot, username=None, trigger="hand"):
    """a post mortem or a review of messages, from start to end; returns a summary"""
    started = datetime.now()
    entry = {"time": now(), "username": username or "", "kind": kind, "gameId": game_id, "slot": slot,
             "trigger": trigger, "ok": False}
    try:
        entry["username"], reply, message = GAME_RUNS[kind](game_id, slot, username)
        entry.update(tokens(reply))
        entry.update(ok=True, message=message)
    except (RunError, OSError, ValueError, KeyError, subprocess.TimeoutExpired) as error:
        entry["message"] = "Zeitüberschreitung" if isinstance(error, subprocess.TimeoutExpired) else str(error)
    finally:
        log_run(entry, started)
    return entry


def tokens(reply):
    usage = reply.get("usage", {})
    return {"inputTokens": sum(usage.get(key) or 0 for key in (
                "input_tokens", "cache_creation_input_tokens", "cache_read_input_tokens")),
            "outputTokens": usage.get("output_tokens")}


def log_run(entry, started):
    entry["seconds"] = round((datetime.now() - started).total_seconds())
    REQUESTS.mkdir(parents=True, exist_ok=True)
    with open(REQUESTS / "runs.jsonl", "a", encoding="utf-8") as log:
        log.write(json.dumps(entry, ensure_ascii=False) + "\n")


def request(username, trigger):
    path = REQUESTS / ("%s.json" % slug(username))
    if path.exists() and json.loads(path.read_text(encoding="utf-8")).get("state") in ("waiting", "running"):
        return False
    write_json(path, {"username": username, "all": False, "trigger": trigger, "state": "waiting",
                      "requested": now(), "message": ""})
    return True


def app_runs_today():
    log = REQUESTS / "runs.jsonl"
    if not log.exists():
        return 0
    entries = [json.loads(line) for line in log.read_text(encoding="utf-8").splitlines() if line.strip()]
    return sum(1 for entry in entries if entry["trigger"] == "app" and entry["time"][:10] == now()[:10])


def read_requests(state):
    found = []
    for path in REQUESTS.glob("*.json"):
        content = json.loads(path.read_text(encoding="utf-8"))
        if content.get("state") == state:
            found.append((content["requested"], path, content))
    return sorted(found, key=lambda item: item[0])


def work():
    # the lock is held, so a request still marked as running belongs to a run that was killed
    for _, path, content in read_requests("running"):
        write_json(path, dict(content, state="failed", finished=now(), message="Lauf wurde abgebrochen."))
    while True:
        waiting = read_requests("waiting")
        if not waiting:
            return
        _, path, content = waiting[0]
        if content.get("trigger") == "app" and app_runs_today() >= DAILY_LIMIT:
            write_json(path, dict(content, state="failed", finished=now(),
                                  message="Tagesgrenze von %d Läufen erreicht." % DAILY_LIMIT))
            continue
        content = dict(content, state="running", started=now())
        write_json(path, content)
        if content.get("kind") in GAME_RUNS:
            entry = run_game(content["kind"], int(content["gameId"]), int(content["slot"]), content["username"],
                             content.get("trigger", "app"))
        else:
            entry = run(content["username"], bool(content.get("all")), trigger=content.get("trigger", "app"))
        write_json(path, dict(content, state="done" if entry["ok"] else "failed", finished=now(),
                              message=entry["message"]))


def lock(wait):
    """one run at a time; returns the open lock file, or None if another run has it"""
    import fcntl
    REQUESTS.mkdir(parents=True, exist_ok=True)
    handle = open(REQUESTS / ".lock", "w")
    try:
        fcntl.flock(handle, fcntl.LOCK_EX | (0 if wait else fcntl.LOCK_NB))
    except BlockingIOError:
        return None
    return handle


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    run_parser = commands.add_parser("run")
    run_parser.add_argument("username")
    run_parser.add_argument("--all", action="store_true")
    run_parser.add_argument("--no-refresh", action="store_true")
    commands.add_parser("request").add_argument("username")
    commands.add_parser("request-next").add_argument("count", type=int)
    for kind in GAME_RUNS:
        game_parser = commands.add_parser(kind)
        game_parser.add_argument("game", type=int)
        game_parser.add_argument("slot", type=int)
        game_parser.add_argument("username", nargs="?")
    commands.add_parser("work")
    args = parser.parse_args()
    if args.command == "run" or args.command in GAME_RUNS:
        with lock(wait=True):
            entry = run(args.username, args.all, not args.no_refresh) if args.command == "run" \
                else run_game(args.command, args.game, args.slot, args.username)
        print(json.dumps(entry, ensure_ascii=False, indent=1))
        sys.exit(0 if entry["ok"] else 1)
    elif args.command == "work":
        handle = lock(wait=False)
        if handle:
            with handle:
                work()
    else:
        names = [args.username] if args.command == "request" else \
            [entry["username"] for entry in find_work()[:args.count]]
        filed = [name for name in names if request(name, "aletheia")]
        print(json.dumps({"requested": filed, "alreadyFiled": [n for n in names if n not in filed]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
