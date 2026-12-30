# Hilfe zu Planetswitch
<!--
Jedes Thema beginnt mit „## Titel“. Die Zeile „Seiten: …“ direkt darunter (optional) nennt die
Routen, auf denen „Wie geht das?“ dieses Thema zuerst zeigt ("" sind die Top Officers).
Änderungen auch in hilfe_en.md und hilfe_fi.md nachziehen: gleiche Themen, gleiche Reihenfolge.
-->

## Erste Schritte

Planetswitch wertet Spiele und Spieler von **planets.nu** aus. Die Seiten im Menü:

- **Top Officers:** die Besten jeder Rasse und wie sich ihre Werte entwickeln
- **Game List** und **Player List:** alle geladenen Spiele und Spieler
- **Konstellationen:** wer mit wem in welchem Spiel war, als Graph
- **Spielerpaare:** wer besonders oft zusammen gespielt hat
- **Spieleranalyse** und **Spielanalyse:** fertige Auswertungen zum Nachlesen

Details und Analysen öffnen sich als **Tab rechts** neben der Seite. Die Tabs bleiben offen, während
du im Menü weitergehst, bis du sie mit dem **X** schließt.

Auf dem Handy liegt das Menü hinter dem Knopf oben links. Die Analysen verdecken dort die Seite; mit
**Zurück** und **Analysen** oben rechts wechselst du hin und her.

Die **Sprache** wählst du unten im Menü. Beim Umschalten lädt die Seite neu und offene Tabs schließen sich.
Die Texte von Aletheia gibt es nur auf Deutsch.

Meldest du dich mit Discord oder einem anderen Anbieter an, kannst du unten im Menü deinen
**Planets-Account verbinden**. Dafür schreibst du einen Code kurz in die Beschreibung deines Profils bei
planets.nu; dein Passwort brauchst du nicht. Danach gibt es auch für dich **Meine Spiele** und **Mein Post-mortem**.

## Top Officers
Seiten: "", topofficers

Oben **Rasse** wählen: Die Tabelle zeigt die aktuellen Top Officers dieser Rasse, das Diagramm
darunter ihren Verlauf. Mit **Wert** bestimmst du, was das Diagramm zeigt: Rating, Platz, Erfahrung oder
versenkte Tonnage.

In jeder Zeile:

- **Graph** zeigt den Spieler in den Konstellationen.
- **Spiele** zeigt seine Spiele in der Game List.
- Der Knopf unter **Spieleranalyse** öffnet seine Analyse als Tab.

## Spiele finden und ansehen
Seiten: Games, details

- **Suchen:** Das Suchfeld der **Game List** sucht in Name und Status, z. B. „Finished“ für beendete Spiele.
- **Sortieren:** auf die Überschrift einer Spalte klicken.
- **Details:** Ein Klick auf ein Spiel öffnet Beschreibung, Spieler und alle Angaben als Tab. Sie kommen
  frisch von planets.nu, das dauert ein paar Sekunden.
- **Spieler-Matrix** ist der zweite Tab in den Details (siehe eigenes Thema).
- Weitere Tabs in den Details zeigen Ereignisse, Punktetabelle und Diagramme des Spiels.

Kommst du über **Spiele** bei den Top Officers, siehst du nur die Spiele dieses Spielers. **alle Spiele
anzeigen** hebt das wieder auf.

## Punkte und Diagramme eines Spiels
Seiten: rawscores, shipscores, ScoreShipss, events

In der **Game List** auf ein Spiel klicken und in den Details den Tab wählen. Die Daten kommen beim ersten
Anklicken von planets.nu, das dauert ein paar Sekunden.

- **Game Scores:** Planeten, Starbases, Kriegsschiffe und Frachter je Zug und Slot
- **Planets, Capitalships, Freighters** und **Starbases Chart:** derselbe Wert für alle Slots als Diagramm
- **Game Events:** was wann passiert ist, z. B. Beitritte, Bündnisse, Aufgaben und der Sieg; das Neueste steht oben

In den Diagrammen heißt ein **Punkt mit Name**: Ab hier spielt jemand anderes den Slot. **Gestrichelt**
heißt: Der Slot war unbesetzt.

## Spieler finden
Seiten: players

Die **Player List** zeigt alle geladenen Spieler. Ein Klick auf eine Überschrift sortiert. Der Knopf unter
**Spieleranalyse** öffnet die Analyse als Tab; gibt es noch keine, wird sie erst erstellt.

Fehlt ein Spieler? In den **Konstellationen** ein Spiel mit ihm suchen, rechts anklicken und **Spieler laden**.

## Konstellationen: den Graphen lesen
Seiten: graph

Der Graph verbindet Spieler, Spiele und Top Officers. Beim Öffnen zeigt er **Meine Spiele**: dich
und deine Spiele der letzten zwölf Monate. Fehlende lädt die App dabei von planets.nu nach.

Oben in der Auswahl der Suchen findest du auch **Top Officers**: die ersten drei jeder Rasse und die Spiele,
in denen sich mehrere von ihnen getroffen haben. Damit beginnt die Seite, wenn du nicht mit einem
planets.nu-Konto angemeldet bist und auch keines verbunden hast.

- **Gelbe** Spiele sind beendet, **grüne** nicht. Top Officers sind lila Dreiecke.
- Die **Linie** vom Spieler zu einem beendeten Spiel zeigt, wie es für ihn ausging: **gold** gewonnen,
  **blau** überlebt, **rot** besiegt oder vorher ausgeschieden, **grau** nicht bekannt.
- **Bewegen:** mit gedrückter Maustaste ziehen, mit dem Mausrad zoomen.
- **Spiele seit:** zeigt nur Spiele, die ab diesem Tag erstellt wurden (bei **Meine Spiele**
  zwölf Monate, bei **Top Officers** sechs). Feld leeren zeigt alle.

**Rechtsklick auf ein Spiel:** Spieler laden, Scores öffnen, Details anzeigen, Archiv laden.
Bei deinen beendeten Spielen steht dort auch **Mein Post-mortem**.

**Rechtsklick auf einen Spieler:** aktive Spiele oder die ganze History laden, beendete Spiele archivieren,
Spieleranalyse öffnen.

Was du so lädst, kommt zum Graphen dazu. Siehst du danach weniger als erwartet, liegt es oft am Datum
bei **Spiele seit**.

## Konstellationen: filtern und Suchen speichern
Seiten: graph

Der Knopf **Filter** öffnet die Bedingungen.

1. **+ Bedingung** hinzufügen und Label, Eigenschaft, Operator und Wert wählen, z. B. `Player`, `name`, `=` und
   der Name. Bei `IN` mehrere Werte mit Komma trennen.
2. **+ Gruppe** fasst Bedingungen mit UND oder ODER zusammen.
3. **Anwenden** zeigt das Ergebnis.

Achte bei Spielernamen auf Groß- und Kleinschreibung. Für Spieler, die du so nennst, lädt die App ihre
neuesten Spiele von planets.nu nach.

**Speichern:** im Filter einen Namen eintragen und **Speichern**. Suchen sind privat; mit dem Haken bei
**Öffentlich** sehen sie alle. Oben unter **Gespeicherte Suche** holst du sie wieder.

## Spielerpaare
Seiten: playerpairs

Zeigt, welche zwei Spieler oft in denselben Spielen waren.

- **Mindestens gemeinsame Spiele** legt fest, ab wann ein Paar erscheint.
- **Spieler** schränkt auf einen Namen ein, ein Teil davon genügt.
- Ein Klick auf ein **Paar** zeigt die gemeinsamen Spiele mit Rasse und Platz beider, ein Klick auf ein
  **Spiel** dessen Details.

Gezählt werden nur Spieler, die in der Datenbank geladen sind. Ob beide verbündet waren, sagt die Zahl nicht.

## Spieler-Matrix: wer kennt wen?
Seiten: playermatrix, details

Die Matrix zeigt für ein Spiel, welche seiner Spieler schon zusammen gespielt haben. Du findest sie als
zweiten Tab in den Details eines Spiels.

- Die Zahl zählt andere Spiele, in denen beide **zur selben Zeit** dabei waren.
- Ein Klick auf eine Zahl listet diese Spiele mit ihren Siegern auf. Ein Klick auf ein Spiel öffnet seine Details
  mit den Spielanalysen.
- Ein **?** heißt: Die Historie eines Spielers ließ sich nicht laden.

In anonymen Spielen sind die Namen nicht bekannt, dann bleibt die Matrix leer.

## Spieleranalyse
Seiten: playeranalysis, players

Ein Klick auf einen Spieler in der Liste öffnet seine Analyse als Tab. Sie hat drei Teile:

- **Übersicht:** Bilanz und Verlauf der letzten abgeschlossenen Spiele. Unter **Spielverlauf** wählst du ein
  Spiel, unter **Werte** das Diagramm dazu.
- **Vertiefung:** wie der Spieler schreibt und spielt, mit Aletheias Einschätzung und Antworten auf feste Fragen
- **Dialoge:** alle Nachrichten eines Spiels in zeitlicher Reihenfolge, mit Widersprüchen und Auffälligkeiten

Für einen Spieler, der nicht in der Liste steht, gibt es den Knopf für die Analyse in der **Player List**, bei den
**Top Officers** und in den Details eines Spiels.

**Aletheia** ist die KI, die Einschätzungen schreibt. Sie kann sich irren; die Zahlen daneben kommen aus
den Zugdaten.

## Spielanalyse
Seiten: analysis

Wertet die Züge eines Top Officers in einem Spiel aus. Ein Klick auf ein Spiel in der Liste öffnet die
Analyse als Tab:

- **Wirtschaft:** Minen, Fabriken, Planeten, Geld und Mineralien je Zug
- **Tech:** wann welche Starbase aufgerüstet wurde
- **Schiffe:** was gebaut wurde und mit welcher Ausrüstung
- **Schiffshandel:** wer wem welche Schiffe übergeben hat, auf Wunsch auch die gekaperten
- **Siegpunkte** (nur in Victory-Score-Spielen): Punkte aller Spieler und wer wann welchen Titel hatte
- **Kontakte** und **Nachrichten:** wer wann mit wem geschrieben hat

## Post-mortem: warum ging das Spiel so aus?
Seiten: details, Games, playeranalysis

Bei **beendeten** Spielen steht in den Details in der Spielertabelle die Spalte **Post-mortem**. **ansehen** öffnet
ein fertiges, **erstellen …** bietet an, eines anzulegen.

Zwei kürzere Wege: in den **Konstellationen** ein eigenes beendetes Spiel rechts anklicken und **Mein Post-mortem**
wählen, oder in der **Spieleranalyse** die Spalte **Post-mortem** neben dem Namen des Spiels benutzen.

Es beschreibt, welche Entwicklungen zum Ergebnis führten, wie die Hauptgegner arbeiteten und ob es eine Koalition
gegen den Spieler gab. Dafür werden auch die Züge und Nachrichten der Hauptgegner gelesen, die nach Spielende offen
sind. Ältere Post-mortems haben diese Teile erst nach **Neu erstellen**.

Es zeigt außerdem Wendepunkte, was gut lief, was das Spiel gekostet hat und was man beim nächsten Mal anders machen
kann, dazu den Vergleich mit Siegern und Gegnern und die verlorenen Schiffe und Planeten.

Post-mortems, Dossiers und die Bewertung von Dialogen dauern ein paar Minuten. Dossiers und Bewertungen
starten nur Admins. Post-mortems deiner eigenen beendeten Spiele kannst du selbst erstellen lassen, eines pro Tag,
sobald dich ein Admin dafür freigeschaltet hat. Mit Discord angemeldet, musst du dazu auch deinen Planets-Account
verbunden haben.

## Das ist doof: Wünsche abschicken
Seiten: wuensche

Etwas stört, fehlt oder ist unverständlich? **Das ist doof** unten im Menü anklicken, kurz aufschreiben,
abschicken. Die Seite, auf der du gerade bist, und dein Name gehen mit.

Unter **Meine Wünsche** steht, was du abgeschickt hast und wie weit es ist:

- **notiert:** angekommen, aber noch nicht als Aufgabe angelegt
- **offen:** steht auf der Aufgabenliste
- **erledigt:** fertig

## Vertiefungsfragen (nur Admins)
Seiten: vertiefung-fragen

Diese Fragen beantwortet jedes Dossier im Tab **Vertiefung** einer Spieleranalyse. Eine neue Frage unten
eintragen und **Frage hinzufügen**: Aletheia beantwortet sie bei ihren nächsten Läufen.

## Benutzer, Anmeldung und Wünsche einrichten (nur Admins)
Seiten: admin

- **Benutzer:** neue Konten freischalten (zu sehen sind zuerst nur die wartenden, die anderen über die Kästchen „Aktiv“ und „Geblockt“), Rolle ändern, sperren, Discord-Anmeldungen einem Planets-Account zuordnen,
  einzelne Benutzer für Post-mortems ihrer eigenen Spiele freischalten
- **Anmeldung:** Zugangsdaten für Discord und andere Anbieter eintragen, die Anmeldung mit Planets.nu aus- und
  einschalten. Ausschalten geht nur, wenn sich noch ein Admin über einen anderen Anbieter anmelden kann
- **Wünsche (Vikunja):** Adresse, Projekt und API-Token von Vikunja eintragen, dann wird aus jedem Wunsch eine
  Aufgabe. Ohne Vikunja stehen die Wünsche nur unter **Meine Wünsche**. Von dort lassen sie sich später
  nachschicken.
