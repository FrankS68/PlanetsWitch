# Sitzungsübergabe

Stand: 2026-12-24, Branch main

## Stand
- PR #20 bis #28 sind gemergt und laufen auf Spiekeroog (Stand 7d82c84); danach kam nur diese Übergabe dazu.
- Die App bestimmt, wer wann welchen Slot gespielt hat; Diagramme, Spieldetails, Matrix, Spielerpaare und Analysen nutzen das (PR #27).
- Post-mortems für Spieler in beendeten Spielen: Knopf in den Spieldetails, auch für abgelöste Spieler (PR #26 und #27).
- Spieldetails mit Spieler-Matrix öffnen sich als Tab aus Konstellationen, Spielerpaaren und Game List (PR #25).
- Rassen stehen auch bei den Spielerpaaren als „Name (ID)“ (PR #28).
## Entscheidungen
- Regeln zur Slot-Besetzung stehen doppelt in `tools/occupancy.py` und `SlotOccupancy.java`: immer beide ändern, siehe docs/operations.md.
- Alte Spielanalysen auf Spiekeroog sind korrigiert; fertige Texte in Dossiers und Post-mortems wurden nicht neu geschrieben.
- Dossier- und Post-mortem-Texte schreibt nur `tools/dossier_run.py`, siehe docs/operations.md, Abschnitt „Dossiers (Vertiefung)“.
- Zugprüfung für Artemis und Diana liegt nicht hier, sondern in `FrankS68/Diana-planets` (`tools/zugpruefung.py`).
## Stolperfallen
- Eingebauter Browser blockiert Skripte von spiekeroog.fritz.box; SSH-Tunnel auf Port 18081 nutzen (Memory `planetswitch-dev-environment`).
- Mehrere Sitzungen teilen sich den Checkout: vor dem Commit mit `PlanetsWitch/main` vergleichen, Dateien einzeln stagen.
- Zwei Befehle heißen `/savesession`: der Benutzer-Skill schreibt nur ins Memory, der Projektbefehl diese Datei.
- Ein Wechsel in Zug T steht erst ab Zug T+1 in Punktetabelle und Berichten; `ownerid` einer Nachricht ist der Empfänger.
- In Cloud-Sitzungen ist `mvnw` nicht ausführbar: `sh ./mvnw` benutzen; die App braucht zum Start eine laufende Neo4j.
## Offene Punkte
- Zugang über das planets-Login (mit witch-auth) ist nur besprochen; vorher muss Neo4j abgeschirmt werden, siehe Memory `postmortems`.
- Gemergte Branches `postmortem`, `slot-besetzungen` und `pair-race-names` existieren noch; Löschen nur auf Franks Wunsch.
- Sicherung `~/analysis-vor-relabel-2026-12-23.tgz` auf Spiekeroog kann weg, sobald Frank zustimmt.
- Beim Erneuern übernimmt Aletheia interne Wörter („initiated“) vermutlich aus der alten Einschätzung.
- Spalte „Frage“ auf der Frageseite ist in schmalen Fenstern sehr eng; Hinzufügen einer Frage ist im Browser ungetestet.
## Nächster Schritt
- Frank fragen, was als Nächstes ansteht; aus dieser Sitzung ist keine Aufgabe angefangen liegen geblieben.
