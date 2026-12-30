# 0009 The login with planets.nu can be switched off in the app

- **Status:** accepted
- **Date:** 2026-12-30

## Context

Auf einer öffentlichen Instanz will Frank fremde planets.nu-Passwörter gar nicht erst annehmen können
(ADR 0006). Mit ADR 0008 brauchen Benutzer anderer Anbieter diese Anmeldung nicht mehr, um als Spieler
erkannt zu werden.

## Decision

Admins schalten die Anmeldung auf der Seite „Anmeldung“ aus und ein, ohne Neustart. Der Wert steht als
`witch-auth.planets.enabled` in `data/auth/oauth-credentials.properties` und hat dort Vorrang vor
`application.properties`. witch-auth nimmt dann den Knopf von der Login-Seite, `PlanetsLoginGuard`
schließt das Formular `/login/planets`.

Ausschalten geht nur, wenn sich ein anderer Admin schon einmal über einen anderen, noch eingerichteten
Anbieter angemeldet hat. Die Einstellung gilt pro Server.

## Consequences

- Wer angemeldet ist, bleibt es bis zum Abmelden.
- Geprüft wird nur beim Ausschalten. Wer danach die Zugangsdaten des anderen Anbieters löscht oder dem
  letzten Admin die Rolle nimmt, sperrt sich aus. Rückweg: siehe `docs/operations.md`.
