# Claude-Agenten im Challengr-Projekt

Stand: 10. Dezember 2026 (Android in `test-laeufer`, `ui-pruefer`, `sim-vorbereiter`; Skills in `.claude/skills/`)

Eigene Agenten für Claude Code liegen in `.claude/agents/` (eine Markdown-Datei pro Agent). Sie laufen auf
günstigeren Modellen (Haiku, Sonnet) und übernehmen wiederkehrende, klar abgegrenzte Aufgaben. Opus behält die
schweren Sachen: neue Features, Fehlersuche, Design-Entscheidungen und alles, was nach außen geht.

## Übersicht

| Agent | Modell | Schreibt? | Wofür |
|---|---|---|---|
| `test-laeufer` | Haiku | nein | Tests ausführen (Backend, iOS, Android), nur das Ergebnis melden |
| `doku-pfleger` | Sonnet | nur `docs/` + Commit | Wiki einarbeiten, veraltete Seiten pflegen, Tester-Text, Doku-Commit |
| `sim-vorbereiter` | Haiku | nur Test-Harness | Test-Backend, Testdaten, zwei Simulatoren; oder iPhone + Android-Emulator |
| `ui-pruefer` | Sonnet | nur UI-Tests im Harness | Bildschirme per Screenshot prüfen (Simulator oder Emulator) |
| `live-check` | Haiku | nein | Kontrolle nach dem Deploy |
| `feedback-sichter` | Sonnet | nein | Tester-Feedback mit Code und Commits abgleichen |
| `figuren-pipeline` | Sonnet | ja (App, Backend, Assets) | Figuren-Entwurf spielbar machen |

**Haiku** nehmen wir für reines Abarbeiten mit eindeutigem Ergebnis: Befehle ausführen, Ausgaben lesen,
„läuft / läuft nicht“. **Sonnet** nehmen wir, wo es Urteil oder gute Texte braucht: Screenshots beurteilen,
Feedback einordnen, Deutsch schreiben, mehrere Dateien sauber anpassen.

## Die Agenten im Einzelnen

### `test-laeufer` (Haiku)
- **Wann:** immer, wenn Tests laufen sollen, Backend (Maven, H2), iOS-App (xcodebuild) oder Android-App
  (`./gradlew :app:testDebugUnitTest` in `Android/Challengr`, ohne Emulator), ganz oder einzelne Klassen.
- **Ergebnis:** `X grün, Y rot`, pro Fehler Testname, `Datei:Zeile`, erwartet/bekommen.
- **Darf:** Befehle ausführen und lesen. Behebt keine Fehler.
- **Warum es spart:** Die Testlogs sind oft tausend Zeilen lang und landen so nicht im Opus-Kontext.

### `doku-pfleger` (Sonnet)
- **Wann:** nach einem fertigen Feature, Deploy oder Build – oder als **Pflegelauf** („Wiki pflegen“), wenn `pruefen.mjs doku` veraltete Seiten meldet.
- **Im Auftrag mitgeben:** Commits, Build-Nummer, Deploy-Zeit, Backup-Datei, offene Punkte. Für den Pflegelauf reicht „Pflegelauf“.
- **Macht:** arbeitet die Arbeit ins Wiki `docs/wiki/` ein (betroffene Seiten, `offene-punkte.md`, `ueberblick.md`, Eintrag in `log.md`,
  neue Seiten in `index.md`), schreibt den TestFlight-Tester-Text (höchstens 4000 Zeichen) und macht den Doku-Commit. Pusht nie.
  Danach (und im Pflegelauf nur das) überarbeitet er die Seiten, die `node scripts/pruefen.mjs doku` als veraltet oder unverlinkt meldet.
- **Regeln:** keine Passwörter oder Schlüssel in der Doku, die Schule nicht nennen, nichts erfinden.

### `sim-vorbereiter` (Haiku)
- **Wann:** „mach mir zwei Sims zum Testen“.
- **Macht:** führt die Skripte im Test-Harness aus (`~/Developer/ChallengrProjekt/TestHarness`):
  1. `./backend_neu.sh`: Backend aus dem Repo, Harness-Patch, Start. Leert die Datenbank.
  2. `./seed.sh` (`--crowd` für 10 Statisten): Basti und Mia mit Freundschaft, Coins, Stickern und einem Geschenk
  3. `./sims_starten.sh` (`--build` nach Swift-Änderungen): Basti in „Challengr Tests“, Mia in „Challengr Demo B“
- **Danach:** Der Nutzer tippt die Mitteilungs-Abfrage weg und testet selbst.
- **Variante „iPhone + Android“:** Die Android-App kennt noch kein lokales Backend, darum laufen beide Geräte gegen den
  Live-Server: Simulator „iPhone 17 Pro“ mit der echten App aus dem Repo, Emulator `Pixel_10`, beide am Linzer Hauptplatz
  (rund 70 m auseinander). Kein `backend_neu.sh`/`seed.sh`; der Nutzer meldet sich auf beiden selbst mit zwei Testkonten an.

### `ui-pruefer` (Sonnet)
- **Wann:** wenn man wissen will, wie ein Bildschirm aussieht, statt selbst Screenshots zu öffnen.
- **Im Auftrag mitgeben:** welche Bildschirme oder Abläufe und worauf zu achten ist.
- **Macht (iOS):** schreibt einen kleinen UI-Test im Harness (`ChallengrUITests/<Name>Shots.swift`), macht Screenshots,
  schaut sie selbst an und meldet pro Bild ✅ oder das Problem, dazu die 1–3 Bilder, die man sich ansehen sollte.
- **Macht (Android):** startet bei Bedarf den Emulator `Pixel_10`, bedient die App per `adb` (`uiautomator dump`, `input tap`)
  und macht Screenshots mit `adb exec-out screencap -p`. Gibt nie Passwörter ein: Bildschirme hinter dem Login gehen erst,
  wenn sich der Nutzer einmal selbst im Emulator angemeldet hat.
- **Darf:** keinen App-Code ändern.
- **Warum es spart:** Jedes Bild kostet im Opus-Kontext viel. Bei einem Feature waren es schnell 20 Stück.

### `live-check` (Haiku)
- **Wann:** direkt nach `./scripts/deploy-cloud.sh`.
- **Im Auftrag mitgeben:** was neu ist (Spalten, Tabellen, Endpunkte, Umgebungsvariablen).
- **Prüft:** Pods, Logs, Datenbank nur mit `SELECT`, Endpunkte ohne Login (401 = gibt es), ob Secrets gesetzt
  sind (nur ob und wie lang, nie den Wert).
- **Darf:** nichts ändern, kein `kubectl apply/create/delete`, kein Schreiben in die Datenbank.

### `feedback-sichter` (Sonnet)
- **Wann:** wenn neues Tester-Feedback da ist.
- **Im Auftrag mitgeben:** den Pfad zum Export aus dem Dashboard (PDF oder Markdown-ZIP).
- **Macht:** liest Text und Screenshots (PDF über `TestHarness/tools/pdf_seiten.swift`) und gleicht mit Commits,
  Code und Projektstand ab. Ergebnis ist eine Tabelle erledigt, teilweise, offen mit Beleg und Vorschlag, dazu
  welche Einträge man im Dashboard abhaken kann.
- **Darf:** nichts ändern.

### `figuren-pipeline` (Sonnet)
- **Wann:** wenn eine Entwurfs-Figur spielbar werden soll (Kira, Riot, Valka oder die älteren Vorlagen Vex,
  Blaze, Nova, Raven).
- **Im Auftrag mitgeben:** Name, Freischalt-Regel (z. B. Event-ID oder Trophäen-Grenze), Farbe.
- **Macht:** Export aus `Character3D/pipeline/char/preview/`, SceneKit-Modell, Karten-Animation (16 Bilder),
  Bilder und Asset-Katalog, `GameCharacter`, Backend-`CharacterCatalog`, Tests mit Figurenlisten, dann Build
  und Test. Vorbild ist Frost (`0b21597`).
- **Darf:** App- und Backend-Code ändern, aber nicht committen. Opus prüft und committet.

## Skills

Ein **Agent** arbeitet getrennt in eigenem Kontext und meldet nur das Ergebnis, ein **Skill** ist eine Checkliste, die Claude im Chat lädt
und selbst abarbeitet – darum sind die Rückfrage-Schritte (Deploy, Upload, Push, Merge) Skills und keine Agenten.
Skills liegen in `.claude/skills/<name>/SKILL.md`; wann einer geladen wird, entscheidet seine `description`. Inhalte stehen im Wiki, der Skill verlinkt nur.

| Skill | Wofür |
|---|---|
| `ios-release` | TestFlight-Build: Reihenfolge App vs. Backend, Tests, `upload-testflight.sh` (Build-Nummer automatisch), Tester-Text (≤ 4000 Zeichen), danach `doku-pfleger` |
| `android-release` | AAB bauen und in den internen Play-Test – **Gerüst, noch nicht benutzbar** (Signierung, Play-Eintrag, Datenschutz offen) |
| `feature-beide-plattformen` | Feature über Backend → iOS → Android, Ausschlüsse über `X-App-Platform`, Reihenfolge bei neuen Nachrichtentypen, Tests und Selbsttest iPhone + Android |
| `deploy` | Backup prüfen (bei neuen Tabellen/Spalten Pflicht, macht Basti), `deploy-cloud.sh`, danach `live-check` und `doku-pfleger` |

In jedem Skill stehen die Grenzen ausdrücklich: Push, Merge, Deploy, TestFlight- und Play-Upload nur nach Rückfrage, Live-DB nur lesen,
keine Passwörter oder Tokens, die Schule nicht nennen. Aufruf: von selbst bei passender Bitte („mach einen TestFlight-Build“) oder mit `/<name>`.

## Was bewusst kein Agent ist

- **Codesuche:** dafür gibt es den eingebauten Agenten `Explore`.
- **Code-Review:** dafür gibt es den Befehl `/code-review`.
- **Deploy, Push, Merge, TestFlight-Upload, Secrets:** Das geht nach außen und braucht jedes Mal das OK des
  Nutzers. Es bleibt bei Opus. Secrets legt der Nutzer selbst an.
- **Kleinkram** (eine Zeile ändern, eine Datei lesen): Ein Agent startet ohne Vorwissen. Das Briefing kostet
  dann mehr, als es spart.

## Gut zu wissen

- **Neue oder geänderte Agenten und Skills** kennt Claude Code erst in einer **neuen Sitzung**.
- **Bash lässt sich nicht auf „nur lesen“ beschränken.** Bei `test-laeufer`, `live-check` und `feedback-sichter`
  steht „ändert nichts“ in der Anleitung. Zusätzlich gelten die Rechte-Regeln aus `.claude/settings.json` und die
  Auto-Prüfung von Claude Code auch für Agenten.
- **Aufruf:** Man muss nichts tun, Opus gibt passende Aufgaben selbst ab. Man kann es aber ausdrücklich sagen,
  z. B. „lass den test-laeufer das Backend testen“.
- **Ändern:** Die Dateien in `.claude/agents/` sind normales Markdown mit einem Kopf (`name`, `description`,
  `model`, `tools`). Wann ein Agent genommen wird, entscheidet die `description`.
