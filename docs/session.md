# Sitzungsübergabe

Stand: 2026-12-15, Branch main

## Stand
- Tab „Vertiefung“ und Seite `/vertiefung-fragen` sind gemergt (PR #16) und laufen auf Spiekeroog.
- Einzelnes Dossier auf Knopfdruck oder per Hand: PR #18 gemergt, deployt, im Browser mit konstantin geprüft.
- Cronjob für Dossier-Aufträge läuft jede Minute auf Spiekeroog, siehe docs/operations.md, Abschnitt „Dossiers (Vertiefung)“.
## Entscheidungen
- Dossier-Texte schreibt nur `tools/dossier_run.py`, ein Lauf pro Dossier; Aletheia meldet nur Aufträge an (Memory `player-dossiers`).
- Claude bekommt im Dossier-Lauf keine Werkzeuge, damit Spielernachrichten nichts auslösen können.
- Aletheia hat Uranias Aufgaben übernommen, siehe docs/decisions/0005-aletheia-takes-over-urania.md.
## Stolperfallen
- Eingebauter Browser blockiert Skripte von spiekeroog.fritz.box; SSH-Tunnel auf Port 18081 nutzen (Memory `planetswitch-dev-environment`).
- Mehrere Sitzungen teilen sich den Checkout: vor dem Commit mit `PlanetsWitch/main` vergleichen, Dateien einzeln stagen.
- Zwei Befehle heißen `/savesession`: der Benutzer-Skill schreibt nur ins Memory, der Projektbefehl diese Datei.
## Offene Punkte
- Erster Lauf um 09:30 mit `request-next 3` noch nicht beobachtet; offen waren jarolin, kwesy, play und theone.
- Beim Erneuern übernimmt Aletheia interne Wörter („initiated“) vermutlich aus der alten Einschätzung.
- Spalte „Frage“ auf der Frageseite ist in schmalen Fenstern sehr eng; Hinzufügen einer Frage ist im Browser ungetestet.
- Branch `dossier-on-demand` liegt noch auf GitHub; Löschen nur nach Franks OK.
- unsicher: ob der Übergabe-Workflow schon auf knownet und quiz übertragen ist.
## Nächster Schritt
- Auf Spiekeroog `data/dossier-requests/runs.jsonl` und `~/agenten/logs/dossier-work.log` prüfen: Hat Aletheias 09:30-Lauf drei Dossiers angemeldet und wurden sie fertig?
