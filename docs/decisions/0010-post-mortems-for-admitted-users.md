# 0010 Admitted users may request post-mortems of their own games

- **Status:** accepted
- **Date:** 2026-12-30

## Context

Jeder Lauf (Dossier, Post-mortem, Bewertung von Dialogen) kostet Claude-Tokens, höchstens 5 Läufe pro Tag gibt es
aus der App. Auf Spiekeroog durfte sie bisher jeder angemeldete Benutzer starten, auf IONOS nur Admins.

## Decision

- Auf allen Servern gilt dieselbe Regel, die Einstellung `planetswitch.dossier-requests-admin-only` entfällt.
- Ein Admin schaltet Benutzer auf der Seite „Benutzer“ für Post-mortems frei (`PostmortemGrantService`, Tabelle
  `postmortem_grant`). Freigeschaltete dürfen Post-mortems ihrer eigenen beendeten Spiele anfordern, eines pro Tag.
- Dossiers, Bewertungen von Dialogen und Post-mortems anderer Spieler starten nur Admins.

## Consequences

- Welcher Spieler ein Benutzer ist, sagt `OwnPlayerService` (ADR 0008): Discord-Anmeldungen brauchen die Verbindung.
- Spiekeroog und IONOS haben eigene Benutzer, also auch eigene Freischaltungen.
- Auch ein gescheiterter Lauf verbraucht den Tag.

## Rejected alternatives

- Eine dritte Rolle in witch-auth: Rollen gelten dort für alle Apps, und ein Benutzer hat genau eine.
