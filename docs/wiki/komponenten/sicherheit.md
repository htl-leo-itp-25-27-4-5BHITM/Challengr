---
titel: Sicherheit und Datenschutz (TestFlight-Checkliste)
stand: 2026-12-29 20:22
code:
  - Backend/challengrbackend/src/main/java/security/CurrentPlayer.java
  - Backend/challengrbackend/src/main/java/control/LocationPrivacy.java
  - Backend/challengrbackend/src/main/java/control/ProdSecretsGuard.java
  - Backend/challengrbackend/src/main/java/control/NameFilter.java
quellen: [docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md, docs/PROJEKT_STAND.md (bis 10.12.)]
---

# Sicherheit und Datenschutz (TestFlight-Checkliste)

Ausführlich: `docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md`. Grundsätze: [Grundsätze](../entscheidungen/grundsaetze.md).

| Punkt | Commit | Umsetzung |
|---|---|---|
| A1 Datenbank bleibt | `177e4dd` | `%prod`: `schema-management=update`; Stammdaten in `reference-data.sql`, `ReferenceDataSeeder` legt sie nur an, wenn sie fehlen |
| A2 Login-Pflicht | `53a775f`, `aa753fb` | alle persönlichen Endpoints `@Authenticated`, fremde IDs → 403 (`security/CurrentPlayer`); App: `Services/AuthSession.swift` hängt Bearer-Token an, erneuert es, bei 401 zurück zum Login |
| A3 Admin nur für Admins | `53a775f`, `6726bd6` | `@RolesAllowed("admin")`; Dashboard mit Keycloak-Login |
| A4 WebSocket mit Login | `53a775f` | Login beim Upgrade, `?playerId=` wird ignoriert; Logs nur mit Nachrichtentyp |
| A5 Standortschutz | `53a775f` | nearby: eigene gespeicherte Position, max. 300 m, nur aktive/sichtbare, Koordinaten auf ~100 m gerundet (seit 23.12., auch beim Filtern, Sortieren und bei Bewegungsmeldungen); fremde Profile ohne Koordinaten; Sichtbarkeit wählbar (alle, nur Freunde, niemand) |
| A6 Secrets | `177e4dd`, `3399ed1` | keine Fallback-Passwörter in Prod; `ProdSecretsGuard` verweigert den Start mit Standardwerten; `scripts/rotate-secrets.sh` |
| A7 iOS | `1735fad` | Berechtigungstexte, `PrivacyInfo.xcprivacy`, `ITSAppUsesNonExemptEncryption = NO`, nur iPhone |
| B1 Konto löschen | `db3d4da` | `DELETE /api/players/me` + Keycloak-Konto; Battles anonymisiert („Gelöschter Spieler“), Admin-Protokoll ohne ID, Name und Grund. Neue Tabelle mit Spieler-ID: in `AccountDeletionService` und `AccountDeletionTest` eintragen |
| B2 Melden/Blockieren | `b8d7f25` | `/api/safety/…`, Server setzt Blockierung überall durch, Namensfilter, Dashboard-Seite „Meldungen“ |
| B3 Datenschutz | `76b8085`, `918ffc8`, `892b3a0` | `/datenschutz.html` (Dashboard/public), Onboarding-Schritt mit Altersbestätigung ab 14 (seit 23.12. ohne Ausnahme für jüngere) |
| B3 Ergänzung 23.12. | `9379134` | Datenschutzseite nennt Messwerte der Challenges und Nutzungstage (Zweck, Rechtsgrundlage, Löschung) |
| B4 Speicherdauer | `db3d4da` | Konten nach 365 Tagen Inaktivität gelöscht |
| B5 Prüfer-Zugang | `05219c0` | Konto `applereview` + Übungsmodus gegen den Trainings-Dummy (Bot), kein zweiter Spieler nötig; offen: App-Review-Notiz in App Store Connect |

**Fremde Daten (seit 23.12.):** `battles`, `points-history`, `streak`, `log`, `profile`, `loudness-best`, `points` und `characters` unter `/api/players/{id}/`
gibt es nur für das eigene Konto (Admins dürfen weiter), sonst 403. Offen für alle Angemeldeten bleiben `/players/{id}` (ohne Standort) und `/stats`,
weil die App damit fremde Profile zeigt. Tests: `SecurityChecklistTest`.

**Fremde herausfordern (seit 23.12.):** nur aus der Nähe, mit Stundenlimit und Pause nach Ablehnung, Mutproben nur unter Freunden.
Regeln und Zahlen: [Battle-Ablauf](../systeme/battle-ablauf.md).

**Bann (seit 04.12.):** Gesperrte kommen an keinen REST-Endpunkt außer Konto löschen; der Bann trennt die offene WebSocket-Verbindung,
Gesperrte werden beim Verbinden gleich wieder getrennt. Entbannen erst in Keycloak, dann in der DB. Tests: `BanTest`.
Seit 29.12. zeigen beide Apps einen Sperr-Bildschirm mit Ende und Grund (iPhone ab dem nächsten Build).

**Datenschutzseite (29.12., noch nicht live):** gilt für iPhone und Android, nennt Kartendienst (Apple Karten bzw. OpenFreeMap) und den QR-Scanner von Google.
