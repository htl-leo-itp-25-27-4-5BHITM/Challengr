---
name: feature-beide-plattformen
description: Checkliste für ein Feature, das Backend, iOS und Android betrifft – Reihenfolge Backend → iOS → Android, Plattform-Ausschlüsse über den Header X-App-Platform, Reihenfolge bei neuen Nachrichtentypen, Tests, Selbsttest iPhone + Android, Wiki. Verwenden bei „bau das Feature für beide Apps“, „auch für Android“, „neue Challenge / neuer Nachrichtentyp“, „gilt das auch auf Android?“.
---

# Feature für beide Plattformen

Quellen: `docs/wiki/systeme/liga-trophaeen.md` (Android-Ausschluss), `docs/wiki/komponenten/android.md`, `docs/wiki/komponenten/backend.md`,
`docs/wiki/stolperfallen/testflight.md`, `docs/wiki/stolperfallen/features-testen.md`.

## Grenzen
- **Push, Merge, Deploy, TestFlight- und Play-Upload nur nach Rückfrage** bei Basti.
- Live-Datenbank nur lesen. Keine Passwörter oder Tokens. Die Schule nicht nennen.
- Minderjährige Tester: nichts an Tageszeit/Nacht koppeln, nur öffentliche Orte, nichts Gefährliches.

## Checkliste
1. **Spielregel festhalten:** WENN/DANN, Zahlen, Sonderfälle – passt sie auf beide Plattformen? Fehlt Android etwas (Mikrofon-Pegel, Liegestütz-Sensor, Kamera)?
2. **Backend zuerst** (`Backend/challengrbackend/`): Endpunkt bzw. WebSocket-Nachricht, Tests.
   Plattform-Unterschiede über den Header `X-App-Platform` (`ios`/`android`, ohne Header = iOS) und `X-App-Version`; gemerkt in `control/AppClients.java`,
   gesetzt von `boundary/AppClientFilter.java`. Vorbild: Liga Real-Life lost bei Android keine Schrei-, Liegestütz- und Foto-Challenge aus (`AppClientsTest`).
3. **iOS** (`Swift/Challengr/`): Feature bauen, Texte in den String-Katalog (Englisch, `docs/wiki/befehle.md`).
4. **Android** (`Android/Challengr/`, Branch `feature/android`): gleiches Verhalten; kann Android es noch nicht, dann serverseitig über `X-App-Platform` ausschließen statt halb anbieten.
5. **Neue Challenges oder Nachrichtentypen:** alte Apps kennen sie nicht → erst Apps verteilen, Backend später deployen (`stolperfallen/testflight.md`).
   Ausnahme Figuren/Skins/Sticker: erst Backend. Neues nur an Apps schicken, die es melden: Namen in `AppFeatures` (iOS, Android) ergänzen, am Server `AppClients.allSupport` prüfen.
6. **Tests:** Agent `test-laeufer` für alle drei (Backend, iOS, Android).
7. **Selbsttest:** Agent `sim-vorbereiter`, Variante „iPhone + Android“ – läuft **gegen den Live-Server** (Android kennt kein lokales Backend),
   also erst nach dem Deploy des Backend-Teils sinnvoll; Basti meldet sich selbst an und testet. Nur iOS-Teil: Variante „zwei iPhones“ (lokales Backend).
8. **Committen** in kleinen Schritten, **Wiki einarbeiten** mit `doku-pfleger` (Seite in `docs/wiki/systeme/` mit WENN/DANN, Android-Sonderfall).
9. Danach je nach Reihenfolge Skills `deploy` und `ios-release` (Android: `android-release`, noch Gerüst).
