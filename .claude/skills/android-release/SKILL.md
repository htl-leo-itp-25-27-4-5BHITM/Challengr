---
name: android-release
description: Android-Release-Build (AAB) bauen, signieren und in den internen Test der Google Play Console bringen. GERÜST – noch nicht benutzbar, weil Play noch nicht bereit ist. Verwenden bei „mach einen Android-Release“, „AAB bauen“, „lade die Android-App in Play hoch“, „interner Test Android“.
---

# Android-Release (Google Play, interner Test)

> **Noch nicht benutzbar (Stand 10.12.2026).** Offen:
> - keine Release-Signierung in `Android/Challengr/app/build.gradle.kts` (kein `signingConfig`, kein Upload-Schlüssel; Keystore samt Passwort gehört in Bitwarden „Challengr“, nie ins Repo)
> - App in der Play Console nicht angelegt, kein interner Test, Formular „Datensicherheit“ und Zielgruppe fehlen
> - App erst bei Phase 1 von 6 (`docs/projekt/Android-Roadmap.md`), Datenschutz-Seite erwähnt Android noch nicht (`docs/wiki/offene-punkte.md`)
> - `versionCode` wird noch von Hand gesetzt (steht auf 1)
>
> Bis das erledigt ist: Basti sagen, dass ein Release noch nicht geht, und auf die offenen Punkte verweisen. Skill dann hier vervollständigen.

Quellen: `docs/projekt/Android-Stand.md`, `docs/projekt/Android-Roadmap.md` (Abschnitt 6 „Google Play – vorher wissen“), `docs/wiki/komponenten/android.md`.

## Grenzen
- **Play-Upload, Deploy, Push und Merge nur nach Rückfrage** bei Basti.
- Keine Passwörter, Keystore-Dateien oder Tokens in Code, Doku oder Commits. Keystore-Passwort gibt Basti selbst ein.
- Live-Datenbank nur lesen. Die Schule nicht nennen (Application-ID ist `com.challengrapp.challengr`).

## Checkliste (Gerüst)
1. **Stand prüfen:** offene Punkte oben erledigt? Sonst abbrechen.
2. **Reihenfolge wie bei iOS:** neue Figuren/Skins/Sticker erst Backend, neue Challenges/Nachrichtentypen erst App (`docs/wiki/stolperfallen/testflight.md`).
3. **Tests grün:** Agent `test-laeufer` (Android).
4. **`versionCode` erhöhen** in `app/build.gradle.kts` (jeder Upload braucht einen höheren).
5. **Bauen:** in `Android/Challengr` `./gradlew :app:bundleRelease` → `app/build/outputs/bundle/release/app-release.aab`.
6. **Signierung prüfen** (`jarsigner -verify` bzw. Play App Signing) – offen, siehe oben.
7. **Rückfrage an Basti**, dann AAB in der Play Console unter „Interner Test“ hochladen (macht Basti im Browser) und Tester-Liste wählen.
8. **Wiki einarbeiten:** Agent `doku-pfleger` mit versionCode, Commits, Stand des Tests.
