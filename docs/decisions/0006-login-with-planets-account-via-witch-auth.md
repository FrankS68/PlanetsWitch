# 0006 Login with a planets.nu account via witch-auth

- **Status:** accepted
- **Date:** 2026-12-24

## Context

Die App war für jeden offen, der sie erreicht. Frank möchte sich mit dem eigenen planets.nu-Konto
anmelden. planetswitch nutzt von planets.nu nur die API-Anmeldung mit Name und Passwort.

## Decision

- Die Anmeldung steckt in witch-auth (ab 1.4.0, `de.witchcafe.auth.planets`) und ist dort standardmäßig aus.
- witch-auth prüft Name und Passwort per POST über https bei planets.nu. Passwort und API-Key werden
  weder gespeichert noch geloggt.
- Wer hinein darf, legt der Admin in der App fest (Seite „Benutzer“: freischalten, blockieren). Der
  erste Admin steht in `witch-auth.first-admin-user`, `witch-auth.planets.allowed-users` ist nur eine
  zusätzliche, meist leere Liste. Nach fünf Fehlversuchen in zehn
  Minuten ist für diese Adresse und diesen Namen Pause.
- Benutzer liegen in einer H2-Datenbank unter `data/auth/`, die Spieldaten bleiben in Neo4j.
- planetswitch nutzt dafür `witch-parent` (Spring Boot 4.1, Vaadin 25.3).
- `/api/**` ist nur mit Bearer-Token erreichbar (`planetswitch.api.token`), für Aletheia und Skripte.

## Consequences

- Der Docker-Build braucht ein GitHub-Token (`read:packages`) in `.github_token`.
- https liefert der Caddy auf Spiekeroog (`deploy/planetswitch.caddy`, Port 8443, nur Heimnetz). Auf
  einer https-Seite läuft auch die Graph-Verbindung zu Neo4j über diese Adresse.
- Port 8081 bleibt für Aletheia ohne https offen; Menschen melden sich dort nicht an.
- Neo4j ist weiter direkt erreichbar, und die Graph-Ansicht gibt ihr Passwort an den Browser. Vor
  einem Zugang von außen muss das gelöst sein.

## Rejected alternatives

- Nur Spring Security in planetswitch: kleiner, aber ohne Benutzerverwaltung und ohne spätere
  Anmeldung über GitHub, Discord usw.
