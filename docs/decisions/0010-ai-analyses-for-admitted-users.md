# 0010 Admitted users may request AI analyses

- **Status:** accepted
- **Date:** 2026-12-30

## Context

Jeder Lauf (Dossier, Post-mortem, Bewertung von Dialogen) kostet Claude-Tokens, höchstens 5 Läufe pro Tag gibt es
aus der App. Auf Spiekeroog durfte sie früher jeder angemeldete Benutzer starten, auf IONOS nur Admins.

## Decision

- Auf allen Servern gilt dieselbe Regel, die Einstellung `planetswitch.dossier-requests-admin-only` entfällt.
- Ein Admin schaltet Benutzer auf der Seite „Benutzer“ für KI-Analysen frei (`AiGrantService`, Tabelle
  `postmortem_grant`). Das Recht gilt für alle drei Arten und für alle Spieler, zusammen für eine Analyse pro Tag.
- Admins dürfen immer, begrenzt nur durch die gemeinsame Tagesgrenze.

## Consequences

- Spiekeroog und IONOS haben eigene Benutzer, also auch eigene Freischaltungen.
- Auch ein gescheiterter Lauf verbraucht den Tag.
- Die Tabelle heißt noch nach der ersten Fassung vom selben Tag, die nur eigene Post-mortems erlaubte.

## Rejected alternatives

- Eine dritte Rolle in witch-auth: Rollen gelten dort für alle Apps, und ein Benutzer hat genau eine.
- Nur eigene Spiele: Wer die KI nutzen darf, soll auch Gegner und Mitspieler auswerten können.
