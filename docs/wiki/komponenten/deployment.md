---
titel: Deployment, Server und Zugänge
stand: 2026-12-29
code:
  - k8s/backend.yaml
  - scripts/deploy-cloud.sh
  - scripts/rotate-secrets.sh
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), docs/projekt/CHRONIK.md]
---

# Deployment, Server und Zugänge

## Leo Cloud

Kubernetes, Namespace `student-it220257`, Images auf ghcr.io, Ordner `k8s/` und `scripts/`.
Server `https://it220257.cloud.htl-leonding.ac.at` – Ingress: `/auth` → Keycloak, `/api` + `/ws` → Backend, `/` → Dashboard.
Was gerade live ist: [Überblick](../ueberblick.md). Befehle: [Befehle](../befehle.md). Später eigener Server: [Offene Punkte](../offene-punkte.md).

- Laufen: Backend, Dashboard, Keycloak, Postgres. **WebApp aus** (`k8s/webapp.yaml` → `replicas: 0`, schickt noch keinen Login).
- `deploy-cloud.sh` macht nur `rollout restart`; neue Umgebungsvariablen brauchen `kubectl apply -f k8s/backend.yaml` ([Stolperfallen Backend](../stolperfallen/backend.md)).
- Nach jedem Deploy den Agenten `live-check` laufen lassen.

## Keycloak

Keycloak 24, läuft mit `start-dev`, Daten in Postgres. Theme mit Englisch seit 09.12. (Login-Seite folgt `ui_locales`).
Selbst-Registrierung **an**, „Verify email“ **aus** (kein Mailserver eingetragen). Admin mit 2FA (Authenticator-App).
Benutzer `test` (Admin-Rolle): am 15.10. sollte 2FA entfernt und ein neues Passwort gesetzt werden – falls erledigt, liegt es im Schlüsselbund „Challengr Dashboard test“.
Clients und Rollen: [Backend](backend.md).

## Backups

Vor jedem Deploy mit neuen Tabellen oder Spalten ein Backup in `~/Developer/ChallengrProjekt/Backups/` (lokal, nicht im Repo),
neuestes lokales `challengr-20261223-1812-vor-messwerte.sql.gz`. Dazu nächtliche Backups im Volume `challengr-backup-pvc`, neuestes geprüftes vom 29.12. Alle Backups: `docs/projekt/CHRONIK.md` und [Log](../log.md).

## Wo die Passwörter liegen (nie im Repo)

| Schlüsselbund-Eintrag (macOS) | Wofür |
|---|---|
| Challengr Leo Cloud Postgres | Datenbank |
| Challengr Leo Cloud Keycloak-Admin | Keycloak-Admin-Konsole (`…/auth/admin`, Benutzer `admin`) |
| Challengr Apple-Prüfer-Account | App-Login `applereview` |
| Challengr Dashboard test | Dashboard-Login `test` (nur, wenn am 15.10. so gespeichert) |
| Challengr Firebase Dienstkonto | Firebase-Projekt `challengr-e9de8` (FCM für Android), JSON als base64: `… -w \| base64 -d` |

Anzeigen: `security find-generic-password -s "<Eintrag>" -w`. Postgres/Keycloak-Admin stehen zusätzlich im Kubernetes-Secret `challengr-secrets`.
Verloren? `./scripts/rotate-secrets.sh` setzt neue (zuletzt 12.10.).
Weitere Secrets: `challengr-apns` (APNs), `challengr-firebase` (FCM), `challengr-asc` (App-Store-Connect-API, Issuer-ID, Key-ID, Schlüssel;
die .p8-Datei selbst sicher aufheben, Apple lässt sie nur einmal herunterladen).
**Bitwarden (in Arbeit):** alle Zugangsdaten sollen in den Ordner „Challengr“, danach ist Bitwarden die Hauptquelle ([Offene Punkte](../offene-punkte.md)).

## Git

`feature/liga-modus` ist auf GitHub aktuell und wurde am 02.12. per PR #172 nach `main` gemergt (Merge-Commit `5cb781d`; davor #160 am 05.11.),
danach #173–#176. Android-Arbeit auf `feature/android`. Backup-Branch `backup/riss-waechter` und Tag `riss-waechter-letzter-stand` liegen auf GitHub.
Seit 10.12. gehen auch Karte (#177) und Android/Wiki per PR direkt nach `main`; `feature/liga-modus` ist seitdem nicht mehr der Hauptzweig.
GitHub-Insights zählt nur `main` – neue Arbeit also per PR mergen.
