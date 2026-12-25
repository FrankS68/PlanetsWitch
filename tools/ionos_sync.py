"""Connects planetswitch on IONOS with Spiekeroog, where Claude runs.

  python3 -I tools/ionos_sync.py        one round; cron on Spiekeroog calls it every minute

One round: fetch the requests filed on IONOS and put the new ones into data/dossier-requests, where
tools/dossier_run.py works them off; then send data/analysis and the state of all requests to IONOS.
Spiekeroog always starts the connection, IONOS cannot reach it.

A file that is newer on IONOS stays as it is (somebody refreshed the numbers there), nothing is deleted.
IONOS is reachable from the internet, so what comes from there is checked and written anew: it can
only ask for a known kind of run, and it counts for the daily limit of dossier_run.py.

The hosts "ionos-analysis" and "ionos-requests" are entries in ~/.ssh/config, each with a key that
can only do rsync in that one directory on IONOS, see docs/ionos.md.
"""
import fcntl
import hashlib
import json
import re
import shutil
import subprocess
import sys
import tempfile
from datetime import datetime
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "data"
ANALYSIS = DATA / "analysis"
REQUESTS = DATA / "dossier-requests"
STATE = Path.home() / "agenten" / "ionos-sync"
KINDS = ("postmortem", "dialogue")
OPEN = ("waiting", "running")
MAX_SIZE = 10_000


def slug(username):
    return re.sub(r"[^a-z0-9_-]+", "_", username.lower())


def rsync(*args):
    command = ["rsync", "--times", "--timeout=30", "-e", "ssh -o BatchMode=yes -o ConnectTimeout=10", *args]
    result = subprocess.run(command, capture_output=True, text=True, timeout=600)
    if result.returncode:
        raise OSError("rsync %s: %s" % (args[-1], (result.stderr.strip().splitlines() or ["?"])[0]))


def read(path):
    try:
        if path.is_symlink() or path.stat().st_size > MAX_SIZE:
            return None
        content = json.loads(path.read_text(encoding="utf-8"))
        return content if isinstance(content, dict) else None
    except (OSError, ValueError, RecursionError):
        return None


def checked(content):
    """the file name and the content of a waiting request, only with the known fields; None if it is not one"""
    username, kind, requested = (content.get(key) for key in ("username", "kind", "requested"))
    if content.get("state") != "waiting" or not isinstance(username, str) or not isinstance(requested, str) \
            or not 0 < len(username.strip()) <= 60 or not username.isprintable():
        return None
    try:
        datetime.strptime(requested, "%Y-%m-%dT%H:%M:%S")
    except ValueError:
        return None
    request = {"username": username, "all": content.get("all") is True, "trigger": "app", "state": "waiting",
               "requested": requested, "message": ""}
    if kind is None:
        return "%s.json" % slug(username), request
    game_id, slot = content.get("gameId"), content.get("slot")
    if kind not in KINDS or type(game_id) is not int or type(slot) is not int \
            or not 0 < game_id < 10**9 or not 0 < slot < 100:
        return None
    request.update(kind=kind, gameId=game_id, slot=slot)
    return "%s-%d-%d-%s.json" % (kind, game_id, slot, slug(username)), request


def accept(incoming):
    """files the new requests from IONOS here; returns their names"""
    accepted = []
    for path in sorted(incoming.glob("*.json")):
        found = checked(read(path) or {})
        if not found:
            continue
        name, request = found
        target = REQUESTS / name
        if target.exists():
            local = read(target)
            # open here already, or this one was taken over in an earlier round
            if local is None or local.get("state") in OPEN or local.get("requested", "") >= request["requested"]:
                continue
        temp = target.with_suffix(".sync")
        temp.write_text(json.dumps(request, ensure_ascii=False, indent=1), encoding="utf-8")
        temp.replace(target)
        accepted.append(name)
    return accepted


def fingerprint():
    """changes with every changed file, and once an hour so that IONOS gets repaired by itself"""
    lines = [datetime.now().strftime("%Y-%m-%dT%H")]
    for directory in (ANALYSIS, REQUESTS):
        for path in sorted(directory.glob("*.json")):
            stat = path.stat()
            lines.append("%s %d %d" % (path, stat.st_mtime_ns, stat.st_size))
    return hashlib.sha256("\n".join(lines).encode()).hexdigest()


def send():
    current, sent = fingerprint(), STATE / "sent"
    if sent.exists() and sent.read_text() == current:
        return
    with tempfile.TemporaryDirectory() as directory:
        # the states first and sent last: a request that is done there must have its result there
        for path in REQUESTS.glob("*.json"):
            shutil.copy2(path, directory)
        only_json = ("--dirs", "--update", "--include=*.json", "--exclude=*")
        rsync(*only_json, "%s/" % ANALYSIS, "ionos-analysis:./")
        rsync(*only_json, "%s/" % directory, "ionos-requests:./")
    sent.write_text(current)


def main():
    STATE.mkdir(parents=True, exist_ok=True)
    with open(STATE / ".lock", "w") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            return
        try:
            with tempfile.TemporaryDirectory() as directory:
                rsync("--dirs", "--max-size=%d" % MAX_SIZE, "--include=*.json", "--exclude=*", "ionos-requests:./",
                      "%s/" % directory)
                for name in accept(Path(directory)):
                    print("%s Auftrag von IONOS: %s" % (datetime.now().isoformat(timespec="seconds"), name))
            send()
        except (OSError, subprocess.TimeoutExpired) as error:
            sys.exit("%s %s" % (datetime.now().isoformat(timespec="seconds"), error))


if __name__ == "__main__":
    main()
