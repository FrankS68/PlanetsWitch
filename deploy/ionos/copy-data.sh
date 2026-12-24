#!/usr/bin/env bash
# Copies the data of planetswitch from Spiekeroog to IONOS, see docs/ionos.md.
# Runs on a computer that reaches both by ssh (Git Bash on Windows); the data passes through it.
#
#   copy-data.sh neo4j   graph database; stops the app on Spiekeroog for one or two minutes
#   copy-data.sh files   data/ (archives, analyses) without the users in data/auth
#
# Both overwrite what is on IONOS. planetswitch must not be running there.
set -euo pipefail

FROM=${FROM:-spiekeroog}
TO=${TO:-ionos}
DIR=planetswitch
DUMP=backup/copy-neo4j.dump

on() { ssh -n "$1" "cd ~/$DIR && $2"; }

target_must_be_stopped() {
	if [ -n "$(on "$TO" 'docker compose ps -q')" ]; then
		echo "planetswitch läuft auf $TO, dort zuerst: docker compose down" >&2
		exit 1
	fi
}

copy_neo4j() {
	if on "$FROM" 'pgrep -f "[r]un-agent.sh aletheia|[d]ossier_run.py run"' > /dev/null; then
		echo "Auf $FROM arbeitet gerade Aletheia oder ein Dossier-Auftrag, bitte später noch einmal." >&2
		exit 1
	fi
	echo "Neo4j auf $FROM anhalten und sichern ..."
	# started again even when the dump fails
	on "$FROM" "mkdir -p backup && trap 'docker compose up -d --no-build' EXIT && docker compose stop app neo4j \
		&& docker compose run --rm -T --no-deps neo4j neo4j-admin database dump neo4j --to-stdout > $DUMP"
	local sum
	sum=$(on "$FROM" "sha256sum < $DUMP")
	echo "Übertragen ..."
	ssh "$FROM" "cat ~/$DIR/$DUMP" | ssh "$TO" "mkdir -p ~/$DIR/backup && cat > ~/$DIR/$DUMP"
	if [ "$sum" != "$(on "$TO" "sha256sum < $DUMP")" ]; then
		echo "Die Kopie ist unvollständig, nichts eingespielt." >&2
		exit 1
	fi
	echo "Auf $TO einspielen ..."
	on "$TO" "docker compose run --rm -T --no-deps neo4j neo4j-admin database load neo4j --from-stdin --overwrite-destination=true < $DUMP"
	on "$FROM" "rm $DUMP"
	on "$TO" "rm $DUMP"
}

copy_files() {
	echo "data/ übertragen (etwa 2 GB) ..."
	ssh "$FROM" "cd ~/$DIR && tar -cf - --exclude=data/auth data" | ssh "$TO" "cd ~/$DIR && tar -xf -"
	echo "Dateien auf $FROM: $(on "$FROM" 'find data -path data/auth -prune -o -type f -print | wc -l')"
	echo "Dateien auf $TO: $(on "$TO" 'find data -path data/auth -prune -o -type f -print | wc -l')"
}

case "${1:-}" in
	neo4j) target_must_be_stopped; copy_neo4j ;;
	files) target_must_be_stopped; copy_files ;;
	*) sed -n '2,9p' "$0"; exit 2 ;;
esac
