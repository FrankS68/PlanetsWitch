# Betrieb auf Spiekeroog

Spiekeroog ist ein Raspberry Pi 5 im Heimnetz (`spiekeroog.fritz.box`, Debian 12, arm64,
Zeitzone Europe/Berlin). Claude meldet sich per `ssh spiekeroog` als Benutzer `claudine` an
(kein sudo, Mitglied der Gruppe docker). Franks eigenes Konto heißt `frank`.
Details und Historie: Memory `spiekeroog-server`. Stand dieser Datei: 2026-11-16.

## planetswitch-Stack

- Verzeichnis `~/planetswitch` (git-Checkout, Remote `PlanetsWitch`, Branch `main`).
- `docker compose` mit der `docker-compose.yml` aus dem Repo; Container `planetswitch-app-1`
  (App, Port 8081) und `planetswitch-neo4j-1` (Neo4j, HTTP 7475, Bolt 7688, nur auf dem Pi selbst erreichbar, siehe ADR 0007).
- `.env` neben der Compose-Datei enthält Passwort und Ports – Inhalt nie ausgeben.
- Die Neo4j auf Spiekeroog ist die Master-Datenbank; lokales `data/` ist veraltet.
- Image wird auf dem Pi gebaut (~5 min): `docker compose up -d --build`.
- Der Build braucht `.github_token` neben der Compose-Datei (GitHub-Token, `read:packages`).
- Anmeldung mit planets.nu-Konto (ADR 0006): `FIRST_ADMIN_USER` in `.env`,
  weitere Benutzer schaltet der Admin auf der Seite „Benutzer“ frei;
  Client-ID und Secret von Discord trägt er auf der Seite „Anmeldung“ ein;
  Adresse für Menschen `https://spiekeroog.fritz.box:8443` über Caddy (`deploy/planetswitch.caddy`);
  `/api/…` nur mit `API_TOKEN`, dasselbe Token steht als `PLANETSWITCH_API_TOKEN` in `~/.config/agenten/aletheia.env`.
- Anmeldung mit planets.nu aus- und einschalten: Seite „Anmeldung“ (ADR 0009). Kommt kein Admin mehr hinein: in
  `data/auth/oauth-credentials.properties` die Zeile `witch-auth.planets.enabled=false` löschen, das wirkt sofort.
- Öffentliche Instanz auf IONOS: [ionos.md](ionos.md).
- Code aktualisieren: `git fetch && git merge --ff-only PlanetsWitch/main`.
- Python-Tools laufen im App-Container:
  `docker compose exec -T app python3 -I tools/<skript>.py` (`./tools` ist read-only gemountet).
- Auf demselben Pi läuft auch knownet (Ports 8082/7474/7687) – nicht verwechseln.

## Agentinnen

Claude Code läuft headless als `claudine`. Jeder Lauf geht über
`~/agenten/run-agent.sh <name> <arbeitsverzeichnis> [promptdatei]`:

- Prompt aus `~/agenten/<name>-prompt.md`; Sperre per `flock`, Laufzeitlimit 3 h.
- `~/agenten/<name>.model` (optional): Modell, eine Zeile. Derzeit alle auf Sonnet.
- `~/agenten/<name>.gate` (optional, ausführbar): Exit ≠ 0 überspringt den Lauf ohne
  Claude-Aufruf, Eintrag in `logs/<name>-skipped.log`.
- `~/agenten/<name>.colony-tools` (optional): erlaubte Tools für The Colony
  (MCP-Server aus `~/agenten/colony-mcp.json`); ohne Datei keine Colony-Tools.
- Umgebungsdateien `~/.config/agenten/<name>.env` (chmod 600, API-Keys):
  `aletheia.env`, `artemis.env`, `kalliope.env`. Nur die Namen sind hier dokumentiert.
- Logs: `~/agenten/logs/<name>-JJJJ-MM-TT_HHMM.log`, 30 Tage aufbewahrt.

Crontab von `claudine` (Europe/Berlin):

| Zeit | Agentin | Arbeitsverzeichnis | Zweck |
|---|---|---|---|
| 07:00 | Kalliope | `~/agenten/kalliope` | Quellen für knownet (anderes Projekt) |
| 08:30, 11:30, 18:30, 19:30 | Artemis | `~/agenten/artemis` | Fragerunde (08:30/18:30), Spielrunde (11:30/19:30); Gate begrenzt Abendläufe |
| 09:30 | Aletheia | `~/planetswitch` | Hauptlauf: Topofficer-Bericht, Topofficer-Stand, Spiele der Spitzenreiter, Analysen, Antworten |
| 19:00 | Aletheia | `~/planetswitch` | Abendlauf (`~/agenten/aletheia-abend-prompt.md`): Fragen von Artemis, kleine Aufgaben, Kommentare |

Ablauf und Rollen: ADR 0002 (Cron auf Spiekeroog), ADR 0004 (Fragen sind Informationsanfragen) und
ADR 0005 (Aletheia übernimmt Urania). Urania läuft seit 2026-11-19 nicht mehr; ihr Prompt und
`~/agenten/urania` liegen noch auf dem Pi.

## Dossiers (Vertiefung)

`tools/dossier_run.py` bearbeitet genau ein Dossier: Zahlen auffrischen, Claude ohne Werkzeuge die
offenen Fragen beantworten lassen, speichern. Es läuft auf dem Host, weil es `claude` braucht.

```bash
ssh spiekeroog 'cd ~/planetswitch && python3 -I tools/dossier_run.py run <spieler>'        # von Hand
ssh spiekeroog 'cd ~/planetswitch && python3 -I tools/dossier_run.py run <spieler> --all'  # auch Aktuelles neu
```

Der Knopf im Tab „Vertiefung“ und Aletheias Tageslauf legen nur Aufträge in `data/dossier-requests/`
ab. Abgearbeitet werden sie jede Minute von der Crontab (ohne Auftrag kein Claude-Aufruf):

```
* * * * * cd $HOME/planetswitch && python3 -I tools/dossier_run.py work >> $HOME/agenten/logs/dossier-work.log 2>&1
```

**Post-mortems** (ein Spieler in einem beendeten Spiel) gehen denselben Weg: `tools/postmortem.py` rechnet die
Zahlen aus allen Zügen des Spielers aus und liest mit `tools/opponents.py` auch die Züge von bis zu drei
Hauptgegnern (Arbeitsweise, Partnerschaften, Nachrichten; gespeichert werden nur die Partnerschaften), danach schreibt Claude die Einschätzung. Aufträge heißen
`postmortem-<spiel>-<slot>-<spieler>.json`, das Ergebnis liegt in
`data/analysis/postmortem-game<spiel>-slot<slot>.json`. Ohne Spielername gilt der letzte Spieler des Slots.

**Dialoge** (Tab in der Spieleranalyse) zeigen alle Nachrichten eines Spiels aus der Spielanalyse. Die Bewertung von
Widersprüchen und Auffälligkeiten geht ebenfalls diesen Weg: `tools/dialogue.py` stellt je Mitspieler Kämpfe,
Planetenwechsel und Diplomatie-Status zusammen, danach prüft Claude die Nachrichten dagegen. Aufträge heißen
`dialogue-<spiel>-<slot>-<spieler>.json`, das Ergebnis liegt in `data/analysis/dialogue-game<spiel>-slot<slot>.json`.
Der Lauf schreibt auch die Spielanalyse neu, weil Dateien von vor dem 25.12.2026 die Reihenfolge innerhalb eines Zugs
nicht kennen.

```bash
ssh spiekeroog 'cd ~/planetswitch && python3 -I tools/dossier_run.py dialogue <spiel-id> <slot> [spieler]'
```

**Schiffshandel und Victory Score:** Spielanalysen enthalten seit dem 30.12.2026 `trades` (`tools/ship_trades.py`:
übergebene und gekaperte Schiffe je Partner) und `victory` (`tools/victory_score.py`: Punkte und Titel). Ältere Dateien
zeigen dort einen Hinweis; neu schreiben sie `game_analysis.py --force` (mit Archiv), `player_deep_analysis.py --force`
sowie jedes neue Post-mortem und jede Dialog-Bewertung.

**Wer spielte wann?** Ein Slot kann nacheinander mehrere Spieler haben. `tools/occupancy.py` und
`SlotOccupancy.java` lesen das nach denselben Regeln aus den Ereignissen von `game/loadinfo` (Änderungen immer in
beiden). Dateien weiterer Spieler desselben Slots enden auf die Account-ID: `game<spiel>-slot<slot>-<account>.json`.
Spielanalysen von vor dem 24.12.2026 nennen für alle Züge den letzten Spieler; einmalig korrigieren mit
`python3 -I tools/relabel_players.py` (lädt keine Züge, zweiter Lauf ändert nichts).

```bash
ssh spiekeroog 'cd ~/planetswitch && python3 -I tools/dossier_run.py postmortem <spiel-id> <slot> [spieler]'
```

Aus der App sind (Dossiers, Post-mortems und Dialoge zusammen) höchstens 5 Läufe pro Tag möglich (`DAILY_LIMIT`). Alle Läufe mit Dauer und Tokens
stehen in `data/dossier-requests/runs.jsonl`.

## Logbücher

Die Agentinnen haben kein Gedächtnis zwischen Läufen; ihr Stand liegt in Claude-Docs
(Connector `mcp__claude_ai_Claude_Docs__*`):

- „Logbuch Aletheia & Urania" – Anweisungen, Topofficer-Stand, Abschnitt „Fragen von Lomize", Log-Tabelle.
- „Artemis-Logbuch" – Pläne und Notizen von Artemis.
- Kalliope hat ein eigenes Logbuch (knownet).

IDs und Links der Docs stehen im Memory `aletheia-topofficer-agent`.

## Typische Prüfungen (nur lesend)

```bash
ssh spiekeroog 'crontab -l'
ssh spiekeroog 'cd ~/planetswitch && docker compose ps'
ssh spiekeroog 'ls -t ~/agenten/logs | head'
```
