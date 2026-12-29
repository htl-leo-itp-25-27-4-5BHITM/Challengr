---
titel: Backend
stand: 2026-12-29 20:12
code:
  - Backend/challengrbackend/src/main/java/control/PushService.java
  - Backend/challengrbackend/src/main/java/control/FcmClient.java
  - Backend/challengrbackend/src/main/java/security/CurrentPlayer.java
  - Backend/challengrbackend/src/main/java/boundary/MissedResults.java
  - Backend/challengrbackend/src/main/java/control/ProdSecretsGuard.java
  - Backend/challengrbackend/src/main/resources/application.properties
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), docs/projekt/CHRONIK.md]
---

# Backend

Ordner `Backend/challengrbackend/`. Quarkus 3.28 (**Java 21**, `pom.xml` `maven.compiler.release`), REST + Jakarta-WebSocket `/ws/game`, Hibernate/Panache, PostgreSQL, OIDC (Keycloak).
Läuft auf der Leo Cloud, siehe [Deployment](deployment.md). Stolperfallen: [stolperfallen/backend](../stolperfallen/backend.md).

## Login (Keycloak)

Realm `challengr`. Spieler-ID = Token-Claim `sub`. Clients:
- `challengr-ios` (App, PKCE), `challengr-android` (App, PKCE, siehe [Android](android.md)), `challengr-dashboard` (Dashboard, PKCE)
- `challengr-backend` (Token-Prüfung)
- `challengr-admin-api` (Service-Account mit `manage-users`/`view-users` für Sperren und Konto-Löschen)

Realm-Rolle `admin` = Dashboard-Zugriff (aktuell Benutzer `test`; besser: eigene Konten mit Rolle `admin`).
Persönliche Endpunkte sind `@Authenticated`, fremde IDs → 403 (`security/CurrentPlayer`), Admin-Endpunkte `@RolesAllowed("admin")`.
Mehr zur Absicherung: [Sicherheit und Datenschutz](sicherheit.md).

## Push

- **iOS (APNs):** Schlüssel (Key ID `Q2JV5PL6S8`, Team `9CK2N38H9M`) im Kubernetes-Secret `challengr-apns` (vom Nutzer angelegt, Claude darf keine Secrets schreiben).
  Push-Texte sind `loc-key` (deutscher Satz = Schlüssel im String-Katalog der App).
- **Android (FCM):** `FcmClient` liest die ganze Dienstkonto-JSON aus dem Secret `challengr-firebase` (Schlüssel `FIREBASE_SERVICE_ACCOUNT`, optional – ohne ist Push für Android aus).
  Android bekommt reine Daten-Nachrichten (`kind`, `from_id`, `title_key`/`body_key` + `*_args` als JSON-Liste, deutscher Rückfall in `title`/`body`), die App baut die Benachrichtigung selbst (`PushService.fcmMessage`).
  Secret anlegen (Nutzer): `kubectl -n student-it220257 create secret generic challengr-firebase --from-literal=FIREBASE_SERVICE_ACCOUNT="$(security find-generic-password -s "Challengr Firebase Dienstkonto" -w | base64 -d)"`, danach `kubectl apply -f k8s/backend.yaml` und Backend neu starten.
- Der Server pusht nur an Spieler ohne offene Verbindung. Testen: [Features testen](../stolperfallen/features-testen.md).

## WebSocket

- Je Spieler gilt eine Verbindung. Eine neue ersetzt die alte, die mit Code 4001 schließt ([Battle-Ablauf](../systeme/battle-ablauf.md#verbindung-weg-oder-zweites-handy)).
- `boundary/MissedResults.java` hält nicht zugestellte Battle-Ergebnisse 30 min im Speicher, bis die App sie bestätigt.

## Daten

- Prod-Schema per `schema-management=update` (Datenbank bleibt), Stammdaten in `reference-data.sql`, `ReferenceDataSeeder` legt sie nur an, wenn sie fehlen.
- Spaltennamen in Prod ohne Unterstrich (`highesttrophies`, `winnerpointsdelta`).
- Neue Quizfragen: [Befehle](../befehle.md).
- Dashboard (Feedback, Meldungen, Backups): [Dashboard](dashboard.md).
- Spielregeln: [Liga/Trophäen](../systeme/liga-trophaeen.md) und die anderen Seiten unter `systeme/`.
