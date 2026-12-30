# planetswitch auf IONOS (planets.witchcafe.de)

Stand 2026-12-24: vorbereitet, noch nicht gestartet. Die App läuft dort als `claudine` in
`~/planetswitch` hinter dem nginx des Servers: Browser → nginx (https) → `127.0.0.1:8086` → App.
Neo4j ist nur im Docker-Netz erreichbar. Schritte mit `sudo` macht Frank, `claudine` hat dort keins.

## 1. Code und Einstellungen (claudine auf IONOS)

```bash
git clone -o PlanetsWitch https://github.com/FrankS68/PlanetsWitch.git ~/planetswitch
cd ~/planetswitch && mkdir -p backup data/auth
umask 077
cat > .env <<EOF
COMPOSE_FILE=docker-compose.yml:docker-compose.ionos.yml
NEO4J_PASSWORD=$(openssl rand -hex 24)
APP_UID=1001
APP_GID=1001
FIRST_ADMIN_USER=planets:hawkeye418
EOF
```

`API_TOKEN` bleibt weg, `/api/…` ist damit zu. Zwei Dateien legt Frank selbst dorthin, sie dürfen nie in
einen Chat oder ins Repository:

- `.github_token`: GitHub-Token mit `read:packages`, dasselbe wie in `~/knownet-vaadin/.github_token`.
- `planets-credentials.properties`: `planets.username` und `planets.password`. Danach
  `chmod 600`, Eigentümer `claudine` (die App läuft mit deren uid). Fehlt die Datei beim Start, legt Docker an
  ihrer Stelle einen Ordner an.

## 2. Bauen (claudine auf IONOS)

```bash
cd ~/planetswitch && ls -l .github_token planets-credentials.properties && docker compose build app
```

Der Server hat keinen Swap und etwa 2,9 GB frei: vorher `free -m` ansehen und nichts anderes gleichzeitig bauen.

## 3. Daten kopieren (Git Bash auf Franks PC)

```bash
bash deploy/ionos/copy-data.sh files
bash deploy/ionos/copy-data.sh neo4j
```

- `neo4j` hält planetswitch auf Spiekeroog ein bis zwei Minuten an, also nicht um 09:30 und 19:00 (Aletheia).
- Kopiert werden Spiele, Spieler, Analysen, Archive und alle gespeicherten Suchen, auch private.
- Benutzer (`data/auth`) werden nicht kopiert: Auf dem öffentlichen Server ist zuerst nur der Admin
  freigeschaltet, alle anderen und die Discord-Zugangsdaten trägt er dort neu ein.
- Danach laufen beide Stände auseinander. Eine neue Kopie überschreibt, was auf IONOS dazukam.

## 4. Zertifikat (Frank, sudo)

```bash
sudo apt install certbot
sudo mkdir -p /var/www/letsencrypt
sudo cp /home/claudine/planetswitch/deploy/ionos/planets.witchcafe.de-http.conf /etc/nginx/sites-available/planets.witchcafe.de-http
sudo ln -s ../sites-available/planets.witchcafe.de-http /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
sudo certbot certonly --webroot -w /var/www/letsencrypt -d planets.witchcafe.de --deploy-hook "systemctl reload nginx"
```

certbot fragt nach einer E-Mail-Adresse und den Nutzungsbedingungen und erneuert das Zertifikat danach selbst.

## 5. Starten (claudine auf IONOS)

```bash
cd ~/planetswitch && docker compose up -d && docker compose logs -f app
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8086/login     # 200
```

## 6. https freigeben (Frank, sudo)

```bash
sudo cp /home/claudine/planetswitch/deploy/ionos/planets.witchcafe.de.conf /etc/nginx/sites-available/planets.witchcafe.de
sudo ln -s ../sites-available/planets.witchcafe.de /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

Danach https://planets.witchcafe.de öffnen, mit dem planets.nu-Konto anmelden und unter „Anmeldung“
Client-ID und Secret der Discord-Anwendung eintragen. Redirect-URI dort:
`https://planets.witchcafe.de/login/oauth2/code/discord`.

## Zurück

- Von außen zu: `sudo rm /etc/nginx/sites-enabled/planets.witchcafe.de && sudo systemctl reload nginx`
- App anhalten: `docker compose down` (die Daten bleiben; nie mit `-v`).

## Abgleich mit Spiekeroog

Dossiers, Post-mortems und die Bewertung von Dialogen brauchen Claude, das nur auf Spiekeroog läuft.
`tools/ionos_sync.py` verbindet beide, gestartet von Spiekeroog aus:

- Aufträge von IONOS holen, prüfen und in `data/dossier-requests` ablegen. Dort bearbeitet sie `dossier_run.py`;
  sie zählen zur gemeinsamen Tagesgrenze.
- `data/analysis` und den Stand der Aufträge nach IONOS schicken. Auf IONOS neuere Dateien bleiben, gelöscht wird
  nichts.

Crontab von `claudine` auf Spiekeroog:

```
* * * * * cd $HOME/planetswitch && python3 -I tools/ionos_sync.py >> $HOME/agenten/logs/ionos-sync.log 2>&1
```

Wer Aufträge anlegen darf, ist auf allen Servern gleich geregelt, siehe ADR 0010. Die Freischaltungen selbst
stehen wie die Benutzer auf jedem Server getrennt.

Der Zugang besteht aus zwei Schlüsseln auf Spiekeroog (`~/.ssh/ionos_analysis`, `~/.ssh/ionos_requests`, Hosts
`ionos-analysis` und `ionos-requests` in `~/.ssh/config`). In `~/.ssh/authorized_keys` auf IONOS sind sie auf `rsync`
in einem Verzeichnis beschränkt:

```
restrict,command="/usr/bin/rrsync -wo -no-del /home/claudine/planetswitch/data/analysis" ssh-ed25519 …
restrict,command="/usr/bin/rrsync -no-del /home/claudine/planetswitch/data/dossier-requests" ssh-ed25519 …
```

Nicht abgeglichen werden die Datenbank, die Archive in `data/games` und die Benutzer. Neue Vertiefungsfragen immer auf
Spiekeroog anlegen: Eine Frage, die auf IONOS angelegt wird, erreicht Aletheia nicht.
