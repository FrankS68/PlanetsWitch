# 0008 Link other logins with planets.nu accounts by a code in the profile

- **Status:** accepted
- **Date:** 2026-12-29

## Context

Wer sich mit Discord anmeldet, ist für planetswitch kein Spieler: „Meine Spiele“ und „Mein Post-mortem“
fehlen. planets.nu bietet kein OAuth. Die Beschreibung im Profil ist aber ohne Anmeldung lesbar, und nur
der Besitzer des Accounts kann sie ändern.

## Decision

- Der Benutzer schreibt einen Code in seine Beschreibung bei planets.nu, `PlayerLinkService` sucht ihn dort.
  Der Code gilt 30 Minuten und nur für die Anmeldung, die ihn bekommen hat.
- Admins können auf der Seite „Benutzer“ einen Account ohne Nachweis zuordnen.
- Die Verbindung steht in der Tabelle `player_link` (H2, neben den Benutzern) mit der Account-ID, denn
  Namen können sich ändern. Mehrere Anmeldungen dürfen zum selben Account gehören.
- `OwnPlayerService` beantwortet als einzige Stelle, welcher Spieler ein Benutzer ist.

## Consequences

- Die Anmeldungen werden verbunden, nicht verschmolzen: Suchen und Rollen bleiben getrennt (siehe ADR 0007).
- Spiekeroog und IONOS haben eigene Benutzer, also auch eigene Verbindungen.

## Rejected alternatives

- Einmal mit dem planets.nu-Passwort bestätigen: Fremde müssten uns ihr Passwort geben.
- Gleiche Namen bei Discord und planets.nu verbinden: bei Discord kann sich jeder beliebig nennen.
