# 🪐 PlanetsWitch

**PlanetsWitch** ist ein Analyse-Tool für das Online-Strategie-Spiel [Planets.nu](https://planets.nu) ...

## Betrieb mit Docker Compose (z. B. auf spiekeroog)

App und eigene Neo4j laufen per `docker-compose.yml`; das Image baut auch auf arm64 (Raspberry Pi).

```bash
git clone <repo> planetswitch && cd planetswitch
cp .env.example .env                       # NEO4J_PASSWORD eintragen
cp planets-credentials.properties.example planets-credentials.properties   # planets.nu-Login
# .env: FIRST_ADMIN_USER und API_TOKEN setzen, sonst kommt niemand hinein; weitere Benutzer schaltet der Admin in der App frei
# .github_token: GitHub-Token (read:packages) für witch-parent und witch-auth
docker compose up -d --build
```

- App: `http://<host>:8081`, Neo4j-Browser: nur auf dem Rechner selbst `http://localhost:7474`, von außen per ssh-Tunnel (Ports in `.env` änderbar).
- `data/` (Spielarchive, Analysen) liegt neben der Compose-Datei und wird in den Container gemountet.
- Den Graph lädt der Server aus Neo4j (nur lesend); der Browser braucht keine Verbindung zur Datenbank (ADR 0007).
- Bestehende Datenbank übernehmen: lokal `neo4j-admin database dump neo4j --to-path=.`, die Datei als `backup/neo4j.dump` ablegen, dann
  `docker compose stop app neo4j && docker compose run --rm neo4j neo4j-admin database load neo4j --from-path=/backups --overwrite-destination && docker compose up -d`.
- Aletheia/Python-Tools gegen diese Datenbank: `NEO4J_HTTP=http://localhost:7474 python -I tools/topofficer_changes.py`.

## Hilfe und Wünsche

- „Wie geht das?“ unten im Menü zeigt die Themen aus `src/main/resources/help/hilfe.md`; die Zeile `Seiten:` unter einem Thema legt fest, auf welchen Seiten es zuerst kommt. Neue Seiten dort und in `HelpTests` eintragen.
- „Das ist doof“ speichert einen Wunsch (H2, `data/auth`) und legt eine Aufgabe in Vikunja an, wenn ein Admin es unter „Wünsche (Vikunja)“ eingerichtet hat. Ohne Vikunja bleibt der Wunsch unter „Meine Wünsche“ und lässt sich dort später nachschicken.
