---
name: ios-release
description: Neuen iOS-Build für TestFlight bauen und hochladen – Build-Nummer, ./scripts/upload-testflight.sh, Tester-Text, Reihenfolge App vs. Backend, danach Wiki. Verwenden bei „mach einen TestFlight-Build“, „lade die App hoch“, „neuer Build für die Tester“, „Release iOS“ oder wenn ein TestFlight-Build bald abläuft.
---

# iOS-Release (TestFlight)

Details stehen im Wiki, hier nur der Ablauf. Quellen: `docs/wiki/befehle.md`, `docs/wiki/stolperfallen/testflight.md`, `docs/wiki/komponenten/ios.md`.

## Grenzen
- **TestFlight-Upload, Deploy, Push und Merge nur nach Rückfrage** bei Basti (jedes Mal, auch wenn der Skill geladen ist).
- Live-Datenbank nur lesen. Keine Passwörter, Schlüssel oder Tokens in Code, Doku, Commits oder Tester-Text.
- Die Schule nicht nennen (Tester-Text, Commit). Erlaubt: Server-URL und Hotspot „HTL Leonding“ im Spiel.

## Checkliste
1. **Was ist neu?** `git log` seit dem letzten Build (Build-Nummer in `docs/wiki/ueberblick.md`). Alles committet? Nur App oder auch Backend?
2. **Reihenfolge klären** (`docs/wiki/stolperfallen/testflight.md`, `docs/wiki/systeme/figuren-stufen.md`):
   - neue **Figuren, Skins, Sticker** → erst Backend deployen (Skill `deploy`), dann App hochladen.
   - neue **Challenges oder Nachrichtentypen** → erst App hochladen und der Gruppe zuweisen, Backend erst, wenn die meisten Tester aktualisiert haben.
   - nur App → kein Deploy nötig.
3. **Tests grün:** Agent `test-laeufer` (iOS, bei Backend-Änderung auch Backend).
4. **Rückfrage an Basti:** „Build hochladen?“ – erst nach dem OK weiter.
5. **Hochladen:** `./scripts/upload-testflight.sh 9CK2N38H9M` (Team-ID). Die **Build-Nummer setzt das Skript selbst** (`JJMMTTHHMM`, Version bleibt 1.0) – Nummer aus der Ausgabe notieren.
   Ausgabe nicht durch `tail`/`grep` leiten (Fehlercode geht verloren); lange Ausgabe über `node ~/basti-os/werkzeuge/kurz.mjs -- …`.
   Fehler `Failed to Use Accounts` → Basti meldet sich in Xcode neu an (`stolperfallen/testflight.md`).
6. **Tester-Text** `docs/TESTFLIGHT_TESTER_TEXT.md` (Feld „Was soll getestet werden?“): höchstens **4000 Zeichen** (`wc -m`), Deutsch, für Schüler verständlich. Schreibt `doku-pfleger` mit.
7. **Zuweisen:** intern („Team“) sofort da; der Gruppe „Schule“ weist Basti selbst zu, nachdem er getestet hat (`komponenten/ios.md`).
8. **Wiki einarbeiten:** Agent `doku-pfleger` mit Build-Nummer, Commits, ob Backend nötig war, offene Schritte (Zuweisung, Deploy später).
