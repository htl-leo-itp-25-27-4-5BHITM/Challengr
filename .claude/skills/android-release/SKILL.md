---
name: android-release
description: Android-Release-Build (AAB) bauen, signieren und in den internen Test der Google Play Console bringen. GERÜST – noch nicht benutzbar, weil Play noch nicht bereit ist. Verwenden bei „mach einen Android-Release“, „AAB bauen“, „lade die Android-App in Play hoch“, „interner Test Android“.
---

# Android-Release (Google Play, interner Test)

> **Noch nicht benutzbar (Stand 29.12.2026).** Offen:
> - Upload-Schlüssel fehlt noch (Basti legt ihn an; Keystore samt Passwort gehört in Bitwarden „Challengr“, nie ins Repo)
> - App in der Play Console nicht angelegt, kein interner Test, Formular „Datensicherheit“ und Zielgruppe fehlen
> - Test am echten Handy fehlt, die neue Datenschutz-Seite ist noch nicht live (`docs/wiki/offene-punkte.md`)
>
> Vorbereitet: Release-Build mit R8, Signierung und `versionCode` von außen (`app/build.gradle.kts`).
>
> Bis das Offene erledigt ist: Basti sagen, dass ein Release noch nicht geht, und auf die offenen Punkte verweisen. Skill dann hier vervollständigen.

Quellen: `docs/projekt/Android-Stand.md`, `docs/projekt/Android-Roadmap.md` (Abschnitt 6 „Google Play – vorher wissen“), `docs/wiki/komponenten/android.md`.

## Grenzen
- **Play-Upload, Deploy, Push und Merge nur nach Rückfrage** bei Basti.
- Keine Passwörter, Keystore-Dateien oder Tokens in Code, Doku oder Commits. Keystore-Passwort gibt Basti selbst ein.
- Live-Datenbank nur lesen. Die Schule nicht nennen (Application-ID ist `com.challengrapp.challengr`).

## Checkliste (Gerüst)
1. **Stand prüfen:** offene Punkte oben erledigt? Sonst abbrechen.
2. **Reihenfolge wie bei iOS:** neue Figuren/Skins/Sticker erst Backend, neue Challenges/Nachrichtentypen erst App (`docs/wiki/stolperfallen/testflight.md`).
3. **Tests grün:** Agent `test-laeufer` (Android).
4. **Upload-Schlüssel:** in `~/.gradle/gradle.properties` stehen `challengr.keystore`, `challengr.keystorePassword`, `challengr.keyAlias`, `challengr.keyPassword` (trägt Basti ein). Ohne `challengr.keystore` entsteht ein unsigniertes Release.
5. **Bauen:** in `Android/Challengr` `./gradlew :app:bundleRelease -Pchallengr.versionCode=JJMMTTSS` (muss bei jedem Upload steigen, ohne Angabe 1) → `app/build/outputs/bundle/release/app-release.aab`. Für Push muss `app/google-services.json` da sein.
6. **Signierung prüfen:** `jarsigner -verify` auf das AAB.
7. **Rückfrage an Basti**, dann AAB in der Play Console unter „Interner Test“ hochladen (macht Basti im Browser) und Tester-Liste wählen.
8. **Wiki einarbeiten:** Agent `doku-pfleger` mit versionCode, Commits, Stand des Tests.
