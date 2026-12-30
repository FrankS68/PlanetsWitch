# Sitzungsübergabe

Stand: 2026-12-27, Branch main

## Stand
- PR #30 bis #42 sind gemergt; Spiekeroog und IONOS (https://planets.witchcafe.de) laufen beide auf a9be7d3.
- Anmeldung nötig (planets.nu-Konto über witch-auth, PR #32 und #36); neue Konten schaltet der Admin unter „Benutzer“ frei.
- Neu: private Suchen, Tab „Dialoge“, Analyse aller Spieler eines Spiels, Handy-Ansicht (PR #33 bis #35, #38, #39, #41).
- „Wie geht das?“ zeigt Hilfe aus `src/main/resources/help/hilfe.md`, „Das ist doof“ legt Wünsche in Vikunja an (PR #42).
- Alle gemergten Branches und Worktrees sind am 27.12. gelöscht, lokal und auf GitHub.
## Entscheidungen
- Login über witch-auth, Graph-Abfragen nur auf dem Server: ADR 0006 und 0007.
- Agentinnen laufen nur auf Spiekeroog und bearbeiten Aufträge von IONOS mit, siehe docs/ionos.md, „Abgleich mit Spiekeroog“; wer Aufträge starten darf, steht in ADR 0010.
- Wünsche werden zuerst in der App gespeichert und gehen auch ohne Vikunja nicht verloren; Admins schicken sie später nach.
- Regeln zur Slot-Besetzung stehen doppelt in `tools/occupancy.py` und `SlotOccupancy.java`: immer beide ändern, siehe docs/operations.md.
- Dossiers, Post-mortems und Dialog-Bewertungen schreibt nur `tools/dossier_run.py`, siehe docs/operations.md.
## Stolperfallen
- Mehrere Sitzungen teilen sich den Checkout: eigenen Worktree nehmen, Dateien einzeln stagen; `deploy/ionos/copy-data.sh` zeigt unter Windows nur ein geändertes Dateirecht.
- Auf IONOS nicht mit Maven bauen (zu wenig Speicher): Jar aus dem Container auf Spiekeroog kopieren, Memory `dialogue-review`.
- Oberfläche mit Login lokal testen: Wegwerf-Neo4j und nachgestelltes planets-Login, Rezept im Memory `planetswitch-dev-environment`.
- IONOS erreicht Vikunja nur über die externe API-Adresse, siehe Memory `hilfe-und-wuensche`; Aufgaben liest der MCP-Server `vikunja`, Projekt 5.
- Neue Seiten brauchen ein Hilfethema in `hilfe.md` und einen Eintrag in `HelpTests`; neue statische Dateien eine Freigabe in `PlanetsSecurityConfig`.
## Offene Punkte
- Vikunja #6: Inhalte der Knöpfe aus der Game List als Tabs in die Game Details; am 27.12. lokal in Arbeit, nicht committet.
- Vikunja #1 bis #3: fehlende Dossier-Läufe seit 15.12. prüfen, „initiated“ in Texten, schmale Spalte „Frage“.
- unsicher: ob Vikunja auch auf IONOS eingetragen ist; sonst stehen Wünsche von dort nur dort unter „Meine Wünsche“.
- Sicherung `~/analysis-vor-relabel-2026-12-23.tgz` auf Spiekeroog kann weg, sobald Frank zustimmt.
- docs/ionos.md nennt den Server oben noch „vorbereitet, noch nicht gestartet“; er läuft seit Dezember 2026.
## Nächster Schritt
- Vikunja #6 prüfen: Ist der Umbau der Game Details schon als PR da oder gemergt? Sonst dort weitermachen.
