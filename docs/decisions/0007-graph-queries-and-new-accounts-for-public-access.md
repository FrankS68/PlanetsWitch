# 0007 Graph queries on the server, new accounts wait for approval

- **Status:** accepted
- **Date:** 2026-12-24

## Context

planetswitch soll aus dem Internet erreichbar werden, und man soll sich mit Discord anmelden können.
Bisher bekam jeder angemeldete Browser das Neo4j-Passwort (mit Schreibrechten), und wer sich über
einen OAuth-Anbieter anmeldet, war in witch-auth sofort drin.

## Decision

- Die Abfragen der Graph-Ansicht laufen in `GraphDataService`: nur lesend, höchstens 60 Sekunden und
  20.000 Elemente. neovis zeichnet nur noch, was der Server schickt.
- Eigenes Cypher schreiben nur Admins. Andere können gespeicherte Suchen mit Cypher öffnen.
- Die Aktionen im Kontextmenü rufen den Server auf, nicht mehr `/api/…` (dort gilt nur das Token).
- Neo4j-Ports sind nur auf dem Rechner selbst offen (`NEO4J_BIND`).
- `witch-auth.require-approval=true` (witch-auth 1.5.0): Neue Konten warten auf der Seite „Benutzer“,
  bis ein Admin sie freischaltet. Konten werden dann nicht über die E-Mail-Adresse verknüpft.
- Client-ID und Secret der Anbieter trägt der Admin auf der Seite „Anmeldung“ ein; sie liegen in
  `data/auth/oauth-credentials.properties`.

## Consequences

- Wer Planets- und Discord-Konto nutzt, hat zwei Benutzer mit getrennten privaten Suchen.
- Der Neo4j-Browser geht von einem anderen Rechner aus nur noch per ssh-Tunnel.

## Rejected alternatives

- Neo4j-Benutzer nur mit Leserechten: gibt es in der Community Edition nicht.
