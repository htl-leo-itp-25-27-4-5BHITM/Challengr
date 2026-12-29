---
titel: Log
stand: 2026-12-29 20:32
code: []
quellen: []
---

# Log

Wird nur ergänzt, neuester Eintrag oben. Jeder Eintrag beginnt mit `## [JJJJ-MM-TT] typ | Titel`
(typ: `feature`, `fix`, `deploy`, `build`, `backup`, `entscheidung`, `wiki`), damit man ihn mit grep findet:
`grep -n "^## \[2026-12" docs/wiki/log.md`. Pro Eintrag: was, Commits, welche Wiki-Seiten angepasst wurden.
Alles vor dem 10.12.2026 steht in `docs/projekt/CHRONIK.md` (Rohquelle, wird nicht mehr ergänzt).

## [2026-12-29] feature | Dashboard: ganze Figuren in den Seitenköpfen
Acht Seitenköpfe zeigen die Figur jetzt ganz (140 px) statt des Porträts mit abgeschnittenen Waffen. Glitch, Crash-Dummy und die Startseite behalten das Porträt.
Build und Tests grün, Köpfe breit und schmal nachgestellt angesehen, nicht an der laufenden Seite. **Noch nicht deployt** (wartet auf die Datenschutzseite).
Dazu ein Backend-Test: ein bestätigtes Battle-Ergebnis kommt nach dem App-Neustart nicht wieder.

## [2026-12-29] fix | iPhone-Battle hängt nicht mehr
Zweites Gegenlesen (Karte und Battle): zu spätes Annehmen oder ein verpasster Abbruch ließ die App bis zum Neustart hängen; Bildschirm ging bei Liegestützen aus; das Battle startete unsichtbar hinter offenen Fenstern; die Mikrofon-Frage kam erst während der Messung; Kompass konnte nach einem Netzabbruch neu starten.
Server: Aufgeben in einem beendeten Battle meldet den Status zurück (`75be32d`). iOS `bdee514`, mit dem nächsten Build. Backend 20:41 deployt (`2631761`, Health 200, keine Fehler im Log). Tests: Backend 336, iOS 260 grün.
Im Simulator geprüft: Profil, Shop, Trophy Road und Figurenauswahl schließen beim Battle-Start, Mikrofon-Frage bei der Erklärung, zurückgezogene Anfrage führt zur Karte. Nicht geprüft: Kamera-Frage, Bildschirm bleibt an (nur am Gerät sichtbar).
Angepasst: [Battle-Ablauf](systeme/battle-ablauf.md), [Real-Life-Challenges](systeme/real-life-challenges.md).

## [2026-12-29] fix | Freunde, Konto löschen, QR-Scanner
Beim Gegenlesen gefunden, sechs Fehler: „Konto löschen“ ließ Figuren-Stufen, Quiz-Meldungen und Name im Admin-Protokoll zurück; der iPhone-Scanner schickte jeden Text-QR als Spieler-ID; Gegenanfragen blieben offen und konnten eine beendete Freundschaft zurückholen; Blockieren ließ Herausforderungen laufen; Anfrage-Popup und Blockierte Spieler (iPhone) verschluckten Fehler.
Live geprüft (nur gelesen): keine Reste gelöschter Konten, keine Anfragen ohne Spieler. Backend 20:23 deployt (Health 200, keine Fehler im Log), iPhone mit dem nächsten Build; Popup und Scanner am Gerät noch nicht angesehen. Tests: Backend 336, iOS 258 grün.
Angepasst: [Freunde](systeme/freunde.md), [Sicherheit](komponenten/sicherheit.md).

## [2026-12-29] deploy | Backend: Geschenke und Start-Paket nur einmal
20:09, Commit `9308a82`, ohne Schema-Änderung; Health 200. Gleichzeitige Anfragen gaben aus einem Geschenk mehrere Sticker, umgingen „1 Geschenk pro Freund und Tag“ und verdoppelten das Start-Paket; dazu die Push-Anmeldung bei zwei gleichzeitigen Anfragen (vorher 500). Tests: 332 grün, 1 übersprungen, die Sperre zusätzlich gegen PostgreSQL 17 gemessen.
Angepasst: [Stolperfallen Backend](stolperfallen/backend.md), [Sticker](systeme/sticker.md).

## [2026-12-29] fix | iPhone-Absturz beim Freigeben, Trophäenverlauf auf Android, Steckbrief in der Trophy Road
iOS (nur im Code): `nonisolated deinit` bei allen Klassen außer Singletons (`6571a03`), Karten-Banner unter dem Trophäen-Chip, Hinweis zur Revanche klarer. Android: Trophäenverlauf (`74b9e6d`), Statusleiste nach Größenwechsel, Schriftgröße schließt das Ergebnis nicht (`989e0f1`). Beide: Belohnung in der Trophy Road antippen.
Zweite Emulator-Runde mit der verkleinerten App (R8): keine Abstürze. TestFlight-Upload gescheitert, Xcode ist nicht bei Apple angemeldet.
Angepasst: [Stolperfallen App](stolperfallen/app-swift.md), [Android](komponenten/android.md), [Liga](systeme/liga-trophaeen.md), [offene Punkte](offene-punkte.md).

## [2026-12-29] deploy | Backend: Ergebnis nachliefern mit Bestätigung
19:26, Commit `4cd74c0`, ohne Schema-Änderung; Health 200, keine Fehler im Log. Neue Apps bestätigen Ergebnisse (`result-received`), vorher wird nachgeliefert; Annehmen und Zurückziehen von Anfragen mit Sperre.
Eine erste Fassung hätte alten iPhone-Builds dasselbe Ergebnis doppelt zeigen können, gefunden beim Gegenlesen, nie live gewesen. Tests: 326 grün, 1 übersprungen. CI prüft jetzt auch Android (grün).
Angepasst: [Battle-Ablauf](systeme/battle-ablauf.md), [Backend](komponenten/backend.md), [Überblick](ueberblick.md), `docs/projekt/Android-Handytest.md` (neu).

## [2026-12-29] feature | Abend: Android-Push, Sperr-Bildschirm, Profil und Release-Build; Anmeldung und Verbindung robuster
Android: Push über Firebase, Login übersteht Störungen, Sperr-Bildschirm, Hinweise bei Standort und Karte, Belohnungen, Freund aus dem Popup, Ankündigungen, neue Figur, Trophy Road, Profil, Figuren-Geschichten, Feedback per Mail, Testport (Debug), R8, CI-Job (`563525e`, `6aa891e`, `1b79bf4`, `3bc8ada`, `649318f`, `40f8b8c`, `0e87251`, `cdea177`, `64d6902`).
iOS (nur im Code, kein Build): Anmeldung, gesperrtes Konto, Code 4001, Ergebnis nur einmal (`1a67d99`, `f13bcc2`, `afe4188`). Server: Anfragen zurückziehen und 4001 (`6aa891e`), Ergebnis nachliefern (`afe4188`, noch nicht live). Datenschutz (`110d801`, noch nicht live).
Tests: Backend 325 grün, 1 übersprungen; iOS- und Android-Unit-Tests und Lint grün. iOS nicht am Bildschirm geprüft, 4001 nur mit einem Swift-Skript am lokalen Server gemessen. Echter Push am Gerät ungetestet.
Angepasst: [Überblick](ueberblick.md), [offene Punkte](offene-punkte.md), [Android](komponenten/android.md), [iOS](komponenten/ios.md), [Backend](komponenten/backend.md), [Sicherheit](komponenten/sicherheit.md), [Battle-Ablauf](systeme/battle-ablauf.md), [Features testen](stolperfallen/features-testen.md), [Test-Setup](stolperfallen/test-setup.md), [Stolperfallen Backend](stolperfallen/backend.md), `docs/projekt/Android-Stand.md`, Skill `android-release`.

## [2026-12-29] deploy | Backend und Dashboard
Von Basti freigegeben, ohne Schema-Änderung. Vorher das Backup vom 23.12. 18:12 lokal geprüft, das nächtliche vom 29.12. war vorhanden.
Backend 18:42 (`main`, `7920f4f`) und Dashboard 18:45: Kompass-Ausschluss, gleichzeitige Buchungen, `ownAnswer`, Handy-Menü, Datenmodell; Live-Check ok, alle Seiten 200.
Backend 19:02 (`3bc8ada`): `from_id` statt `from`, Anfragen beim Battle-Start zurückziehen, Code 4001; Health 200, keine Fehler im Log. `battle_metric` 0 Zeilen, `push_token` 2.
Angepasst: [Überblick](ueberblick.md), [Deployment](komponenten/deployment.md), [Quiz-Show](systeme/quiz-show.md), [Liga](systeme/liga-trophaeen.md), [Real-Life-Challenges](systeme/real-life-challenges.md).

## [2026-12-29] fix | Android: Dialoge in den App-Farben, lange Namen, große Schrift
Dialoge und Menüs waren grau, weil die Farbe im Theme fehlte (`ui/theme/Theme.kt`). Lange Namen werden im Quiz und im Ergebnis kleiner statt abgeschnitten, A–D sitzen auch bei großer Schrift mittig.
Im Emulator geprüft: alle Dialoge, Quiz und Schütteln bei 360×640 dp mit Schrift 1.3. Danach noch geändert und nur gebaut: Haken vor dem Namen, Name im Ergebnis.
Angepasst: [Android](komponenten/android.md).

## [2026-12-29] fix | Quiz-Show: eigene Antwort ist nach einem App-Neustart wieder da
Wer mitten in einer Frage neu startete, sah seine Antwort nicht mehr und konnte scheinbar noch einmal tippen (gezählt hat immer die erste). Der Server schickt sie jetzt mit der wiederholten Frage mit (`ownAnswer`), vom Gegner nur, ob er geantwortet hat (`opponentAnswered`).
Alte Apps ignorieren die neuen Felder. Backend **noch nicht deployt**, iPhone mit dem nächsten Build.
Tests: Backend 318, iOS 247 (3 übersprungen) und Android-Unit-Tests grün. Nicht am Bildschirm geprüft.
Angepasst: [Quiz-Show](systeme/quiz-show.md), [offene Punkte](offene-punkte.md).

## [2026-12-29] feature | Android: QR-Code für Freunde und Schrei-Challenge
Freunde: eigenen QR-Code zeigen und andere scannen, gleiches Format wie auf dem iPhone. Schrei-Challenge im Friendly, mit Gehör-Warnung und Mikrofon-Frage. Der Dialog „Freund entfernen“ hat jetzt die Farben der App.
Tests: 73 Unit-Tests grün, Lint ohne Fehler. Im Emulator gegen das lokale Backend: QR zeigen und dekodieren, echter Scan mit virtueller Kamera, Abbrechen, Schrei-Challenge mit erlaubtem und abgelehntem Mikrofon, App-Wechsel während der Messung, 360×640 dp mit Schrift 1.3, Deutsch und Englisch.
Dabei gefunden und behoben: Fehlermeldung nach der Zurück-Taste im Scanner, Uhr lief unter der Mikrofon-Frage weiter, Beschriftung ragte auf kleinen Displays in den Ring (die letzte Änderung daran, beim Schütteln, nur gebaut).
Nicht getestet: echter Ton (im Emulator blieb der Pegel 0), neuer Rekord, iPhone und Android gegenseitig scannen.
Angepasst: [Android](komponenten/android.md), [Freunde](systeme/freunde.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [offene Punkte](offene-punkte.md), `docs/projekt/Android-Stand.md`.

## [2026-12-29] fix | Trophäen und Coins gehen bei gleichzeitigem Speichern nicht mehr verloren
Endete ein Battle, während eine Standort-Meldung desselben Spielers lief, konnte diese Trophäen, Coins und Figur mit dem alten Stand überschreiben. `Player` schreibt jetzt nur geänderte Spalten (`@DynamicUpdate`).
Battle-Ergebnis, Konflikt-Abzug, Shop, Check-in, Aufgaben und Sticker sperren den Spieler vor der Buchung und laden ihn frisch (`PlayerRepository.lockFresh`). Keine Datenbank-Änderung, **noch nicht deployt**.
Drei neue Tests, ohne die Korrektur rot. Ob das auch der einmalige Ausfall von `GameSocketTest.battlePayloadsCarryNamesAndCharacters` am 23.12. war, ist nicht bewiesen, passt aber zum Bild.
Angepasst: [Stolperfallen Backend](stolperfallen/backend.md), [offene Punkte](offene-punkte.md).

## [2026-12-29] feature | Android: Konto löschen, Revanche, Töne, Profil, Rangliste, Hotspots, Sticker, Aufgaben, Freunde, Nachtkarte
Konto löschen in den Einstellungen; Revanche und Ergebnis als Bild teilen; Töne und Musik mit Schaltern; Profil mit Figuren-Auswahl und Namensänderung; Rangliste; Hotspots mit Check-in; Emotes und Sticker auf der Karte und im Battle, Sticker-Album; Aufgaben und Events; Freunde mit Geschenken; Nachtkarte; Üben gegen den Dummy; Erzfeind; Kopfgeld, goldener Rahmen und Stufe an den Figuren.
Android zeigt jetzt den Spielernamen vom Server statt des Login-Namens. Server: Die Liga lost keine Challenge mehr aus, die ein Handy laut `X-App-Features` nicht messen kann (**noch nicht deployt**).
Tests: 70 Android-Unit-Tests grün, Lint ohne Fehler; Backend 314 Tests grün. Im Emulator gegen das lokale Backend (Englisch): Konto löschen, Profil, Rangliste, Revanche, Teilen, Emotes, Hotspot-Check-in, 360×640 dp mit Schrift 1.3. Zwei Fehler dabei gefunden und behoben (Musik blieb nach kurzem Verlassen aus, „TIPPEN“ am Hotspot war nicht antippbar).
Zweiter Lauf im Emulator (Deutsch und Englisch, klein und normal): Nachtkarte, Aufgaben, Freunde, Sticker-Album und Verschenken, Emotes im Battle, Üben, Erzfeind, Musik, Start ohne Netz, Dunkelmodus im Battle. Vier Fehler dabei und fünf bei einer Durchsicht des Codes gefunden, alle behoben; die vier aus dem Emulator sind dort nachgeprüft, die fünf aus der Durchsicht nur mit Unit-Tests und Build.
Nicht getestet: echtes Handy, echter Login, zwei echte Geräte gegeneinander, Klang.
Angepasst: [Android](komponenten/android.md), [Battle-Ablauf](systeme/battle-ablauf.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [offene Punkte](offene-punkte.md), `docs/projekt/Android-Stand.md`.

## [2026-12-28] feature | Android: Melden, Blockieren und Einstellungen
Einstellungen mit Sichtbarkeit, blockierten Spielern und Abmelden; Melden und Blockieren im Spieler-Popup. Keine Änderung am Server.
Tests: 41 Unit-Tests und Lint grün. Im Emulator gegen das lokale Backend: Sichtbarkeit ändern, Melden (auch mit Anfrage dazwischen), Blockieren und Freigeben, Laden/Speichern/Blockieren ohne Netz, 360×640 dp mit Schrift 1.3, Englisch.
Nicht getestet: echtes Handy, echter Login, Melden ohne Netz, letzte Optik-Korrekturen (deckender Hintergrund, blasse Auswahl beim Laden) nur gebaut. Einmal waren die Statusleisten-Symbole in den Einstellungen direkt nach dem Start schwarz, nicht wiederholbar.
Angepasst: [Android](komponenten/android.md), [offene Punkte](offene-punkte.md), `docs/projekt/Android-Stand.md`.

## [2026-12-27] feature | Android: Sprint, Kompass, Länder-Kompass, Schütteln und Liga Real-Life
Alle vier messen wie auf iOS, „Liga · Real-Life“ steht im Spieler-Popup. Ohne Kompass-Sensor fehlen die beiden Kompass-Challenges.
Tests: 37 Unit-Tests und Lint grün. Im Emulator gegen das lokale Backend mit simuliertem Gegner: alle vier Challenges, ein Liga-Battle (Schütteln, +30 Trophäen), 360×640 dp, automatisches Messen nach 15 s.
Nicht getestet: echtes Handy (Kompass beim Drehen, im Emulator hinkte er nach; Schüttel-Punkte gegen iPhone), Vibration, ungenauer Standort, Handy ohne Kompass (nur Unit-Tests).
Angepasst: [Android](komponenten/android.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [offene Punkte](offene-punkte.md), `docs/projekt/Android-Stand.md`.

## [2026-12-27] feature | iPhone: Revanche und Ergebnis als Bild teilen
Revanche direkt im Ergebnis-Bildschirm (fragen, warten, annehmen, ablehnen), ohne Änderung am Server. Ergebnis als Bild teilen, ohne Namen des Gegners. Neuer Berechtigungstext für „Bild sichern“.
Tests: 246 Unit-Tests, 0 Fehler, 3 übersprungen. UI-Test `R18Shots` gegen das lokale Backend mit simuliertem Gegner auf iPhone 17 Pro und SE mit größter Schrift: fragen, annehmen, ablehnen, abbrechen, zurückziehen, „Weiter“ während des Wartens, Teilen-Fenster.
Nicht getestet: zwei echte Apps gegeneinander, gleichzeitiges Tippen (nur Unit-Test), „Bild sichern“ und echtes iPhone. Noch kein TestFlight-Build.
Angepasst: [Battle-Ablauf](systeme/battle-ablauf.md), [Design](komponenten/design-ios.md), [Test-Setup](stolperfallen/test-setup.md), [offene Punkte](offene-punkte.md).

## [2026-12-26] feature | Android: Quiz-Show in Liga und Friendly
Studio mit beiden Figuren, Countdown, Auflösung, „Frage melden“, Tageslimit im Spieler-Popup, Endstand im Ergebnis. `quiz` steht jetzt in `X-App-Features`.
Tests: 30 Unit-Tests grün. Im Emulator gegen das lokale Backend mit simuliertem Gegner: Liga, Friendly, Neustart mitten in der Frage, Aufgeben, Melden, 360×640 dp mit Schrift 1.3, Englisch.
Nicht getestet: iPhone gegen Android, echter Login, Verbindungsabbruch ohne Neustart (nur Unit-Test), Silbentrennung der Antworten am Bildschirm.
Angepasst: [Android](komponenten/android.md), [Quiz-Show](systeme/quiz-show.md), [offene Punkte](offene-punkte.md), `docs/projekt/Android-Stand.md`.

## [2026-12-26] feature | Android: andere Spieler auf der Karte, Herausfordern im Friendly
Figuren in der Nähe (animiert, aufgefächert, Gedränge mit Liste), Anfrage senden/annehmen/ablehnen/abbrechen, Reaktions-Test, Zeitgefühl, Mutproben, Ergebnis. Nur verbunden, solange die App offen ist.
Debug-Build kann ohne Login ans lokale Test-Backend. Live ist die Kategorie „Customer“ leer: Unter Fremden bleiben im Friendly nur gemessene Challenges.
Tests: 23 Unit-Tests grün, Ablauf im Emulator gegen das lokale Backend mit simuliertem Gegner. Nicht getestet: echter Login, iPhone gegen Android, Mutproben.
Angepasst: [Android](komponenten/android.md), [Test-Setup](stolperfallen/test-setup.md), [offene Punkte](offene-punkte.md), `docs/projekt/Android-Stand.md`.

## [2026-12-25] feature | Dashboard: Menü am Handy zeigt alles, Datenmodell in lesbarer Größe
Handy: feste Kopfzeile mit Knopf „Menü“, der alle elf Punkte und das Konto aufklappt (vorher eine Zeile zum Wischen mit drei sichtbaren Punkten). Neue Seiten beginnen immer oben.
Datenmodell: drei Spalten mit je zwei Bereichen, Start mit „Nur Schlüssel“ bei 100 % statt 59 %.
Tests: 9 bestanden, Produktions-Build ohne Fehler, Menü in vier und Datenmodell in fünf Breiten gegen das lokale Backend gemessen. Nicht deployt.
Angepasst: [Dashboard](komponenten/dashboard.md), [offene Punkte](offene-punkte.md).

## [2026-12-24] deploy | Dashboard mit der Design-Durchsicht live
23:35, `ddf2c32` (PR #206), nur Dashboard. Pod läuft, alle öffentlichen Seiten antworten mit 200. Kein Backup nötig (keine Datenbank-Änderung).
Angepasst: [Überblick](ueberblick.md).

## [2026-12-24] feature | Dashboard: Design-Durchsicht, wichtigste Schwachstellen behoben
Alle Seiten in drei Breiten fotografiert, 21 Schwachstellen in `TestHarness/shots_dashboard/BERICHT.md`. Behoben: Serverfehler sehen nicht mehr wie leere Daten aus, Rückfrage vor Sperren, Löschen und Ankündigungen,
Quizfragen als kompakte Liste mit Zahlen an den Filtern, keine vorausgewählte richtige Antwort, Spieler am Handy mit Detail statt Liste, Roadmap-Titel über den Linien, System zeigt Fehler zuerst und als Wort.
Offen: Datenmodell am Desktop sehr klein, Menü am Handy zeigt nur drei von zehn Punkten.
Tests: 9 bestanden, Produktions-Build ohne Fehler, umgebaute Knöpfe gegen das Test-Backend durchgeklickt. Nicht deployt.
Angepasst: [Dashboard](komponenten/dashboard.md), [Stolperfallen Dashboard](stolperfallen/dashboard.md), [offene Punkte](offene-punkte.md).

## [2026-12-24] fix | iPhone-App: Countdown, Login, Datenschutz-Seite, Nachtkarte, Dummy auf Englisch
Countdown: Faust und Schild berühren sich bei „LOS!“ nicht mehr, der Ring bleibt unter „BEREIT MACHEN“. Login: Lyra und Ragnar haben die Seiten getauscht, Brechts Schwert verdeckt kein Gesicht mehr.
Datenschutz- und Sichtbarkeits-Seite: Der Text läuft unten aus und ein Pfeil zeigt, dass es weitergeht (`HintedScrollView`). Nachtkarte: Bach und Reichweiten-Kreis heller, der Schein um Figuren wächst mit der Dämmerung.
Der Trainings-Dummy heißt auf Englisch überall „Training Dummy“. Die Design-Runde fürs iPhone ist damit durch.
Tests: iOS 236 ohne Fehler (3 davon übersprungen), UI-Tests `R7Shots`, `R8Shots`, `R17Shots`, Bilder in `TestHarness/shots_design_rest6`. Kein TestFlight-Build.
Angepasst: [Design-Regeln](komponenten/design-ios.md), [Karte](systeme/karte.md), [Features testen](stolperfallen/features-testen.md).

## [2026-12-24] fix | iPhone-App: Aufgaben, Friendly-Blatt, Übungs-Dialog und Trophy Road bei großer Schrift und Ladefehlern
Aufgaben: Bei großer Schrift steht die Belohnung neben dem Balken, der Titel hat die ganze Breite. Friendly-Blatt bei Fremden: drei Kategorien in einer Reihe, „Es geht um nichts“ nur noch einmal. Im Popup bricht „QUIZ-SHOW“ nicht mehr um.
Neue Spieler sehen „Üben“ am SE ohne Scrollen, die Untertitel im Übungs-Dialog sind kürzer. Trophy Road: Bei Fehlern oder nach 12 s ohne Antwort kommt „Nochmal“ statt eines endlosen Ladekreises, beim Laden steht keine falsche 0 mehr.
Kleine Texte: Der Reaktions-Test sagt nach der letzten Runde nicht mehr „Weiter geht's“, zwei englische Hinweise sind verständlicher.
Tests: iOS 233 ohne Fehler (3 davon übersprungen), UI-Tests `R10Shots`, `R11Shots`, `R15Shots`, `R16Shots` (`ranks_proxy.mjs` lässt die Ränge ausfallen), Bilder in `TestHarness/shots_design_klein2`. Kein TestFlight-Build.
Angepasst: [Design-Regeln](komponenten/design-ios.md).

## [2026-12-24] feature | iPhone-App: Liegestütze, Reaktions-Test und Zeitgefühl im gemeinsamen Rahmen, Münz-Menü
Die drei Challenges nehmen jetzt `ChallengeLiveScreen`. Liegestütze schicken das Ergebnis selbst ab, der Zähler ist als Unit-Test prüfbar (`AUDIT_PUSHUP_DEMO=1` spielt im Simulator Liegestütze vor).
Lautstärke steht als „72 von 100“ statt in negativen dB, „Shakes“ heißen „Schüttel-Punkte“. Tick und „LOS!“ sind auf 0,4 und 0,7 s gekürzt und überlagern sich nicht mehr. Erklärungen am SE mit größter Schrift: kleinere Bühne, bei den Liegestützen und beim Schreien muss man für den letzten Schritt weiter scrollen.
Münz-Menü: Ein Tipp, während die Kreise noch fliegen, öffnet den Eintrag statt das Menü zu schließen (9 von 9 im Test, vorher 0 von 3).
Angepasst: [Design-Regeln](komponenten/design-ios.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [Test-Setup](stolperfallen/test-setup.md).

## [2026-12-24] wiki | Zwei Tipps ohne richtige Wirkung geklärt: kein Fehler der App
ANNEHMEN ohne Wirkung (01:36): Der Simulator hat das Loslassen des Fingers verschluckt und die Berührung abgebrochen. „Aufgaben“ öffnete das Profil (02:15): Fünf Berührungen kamen nicht vom Test, sehr wahrscheinlich Mausklicks ins Simulatorfenster.
Belegt mit den Protokollen des Simulators, App-Code nicht geändert. Neuer Dauertest `R14Tipps` im TestHarness.
Angepasst: [Test-Setup](stolperfallen/test-setup.md).

## [2026-12-24] fix | iPhone-App: Spieler melden im Spiel-Look, nichts mehr gekürzt bei großer Schrift
„Spieler melden“ ist ein dunkles Blatt mit festem Knopf und eigener Bestätigung. Am SE mit größter Schrift steht der Story-Text ganz da, in der Rangliste rutschen die Trophäen in die zweite Zeile. Die Story hat jetzt Titel und Schließen wie alle Fenster.
Unter dem QR-Code steht kein technischer Link mehr. Die abgeschaltete Kamera-Challenge hat die neuen Knöpfe (nicht am Bildschirm geprüft).
Commit `aa3f423`. Kein TestFlight-Build.
Tests: iOS 229 ohne Fehler (3 davon übersprungen), UI-Tests `R13Shots` (SE größte Schrift Deutsch, Pro Englisch), `testMF01` (an das heutige Menü angepasst) und `testSF02`, Bilder in `TestHarness/shots_design_reste`.
Angepasst: [Design-Regeln](komponenten/design-ios.md).

## [2026-12-24] feature | iPhone-App: laufende Challenges im neuen Look
Schütteln, Sprint, Lautstärke, Kompass und Länder-Kompass haben einen gemeinsamen Rahmen (`ChallengeLive.swift`, `CompassRose.swift`): Zeitring mit großem Wert, eigene Figur, Licht nach Leistung. Sprint und Lautstärke zählen nach „LOS!“ nicht mehr noch einmal 10 s herunter; die Gehör-Warnung steht jetzt in Erklärung und Countdown.
Der Sprint nimmt das GPS der Karte und dauert genau 15 s (vorher 16). Während das Mikrofon misst, spielt die App keine Töne.
Commit `dbc4322`. Kein TestFlight-Build.
Tests: iOS 229 ohne Fehler (3 übersprungen), UI-Test `R12Shots` am iPhone 17 Pro (Deutsch) und SE (größte Schrift), Englisch je Challenge auf einem der beiden, Bilder in `TestHarness/shots_design_laufend`.
Nicht geprüft: echtes iPhone (Schütteln, GPS, Mikrofon, Kompass), echtes Battle mit Gegner.
Angepasst: [Design-Regeln](komponenten/design-ios.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [Test-Setup](stolperfallen/test-setup.md).

## [2026-12-24] feature | iPhone-App: Nachtkarte, Figuren besser erkennbar
Nachts lag eine dunkle Folie über der Cartoon-Karte. Jetzt hat sie eigene Nachtfarben (Straßen heller als der Boden), Figuren haben einen hellen Rand und einen Lichtfleck, der Himmel liegt hinter ihnen. Damit ist das Design-Audit Teil 1 abgearbeitet.
Commit `9546b82`. Kein TestFlight-Build.
Tests: iOS 225 ohne Fehler (3 übersprungen), Bilder der Karten-Demo (`AUDIT_TOON_DEMO`, `AUDIT_FAKE_TIME`) am iPhone 17 Pro in `TestHarness/shots_design_nacht`.
Nicht geprüft: echte Karte mit Login und Bedienoberfläche, Apple-Karte nachts, auf einem echten iPhone, viele Spieler.
Angepasst: [Karte](systeme/karte.md), [Features testen](stolperfallen/features-testen.md).

## [2026-12-24] feature | iPhone-App: leere Zustände mit nächstem Schritt
Statt grauer Zeilen („Noch keine Badges“, „Niemand in deinem Radius“) stehen Figur, Satz und Knopf (`GameEmptyState.swift`): Profil → Üben oder Freunde, Freunde und Rangliste → Freunde hinzufügen, Events → Tagesaufgaben. Offene Badges zeigen Ziel und Stand.
Commit `cb895e9`. Kein TestFlight-Build.
Tests: iOS 222 ohne Fehler (3 übersprungen), UI-Test `R11Shots` am iPhone 17 Pro (Deutsch, Englisch) und SE (größte Schrift), Bilder in `TestHarness/shots_design_leer`.
Nicht gesehen: Events ohne laufendes Event, Freunde-Ladefehler, Standort aus, Suche ohne Treffer, Sticker schenken ohne Freunde, leere Sticker-Auswahl.
Angepasst: [Design-Regeln](komponenten/design-ios.md), [Freunde, Profil und Badges](systeme/freunde.md).

## [2026-12-24] feature | iPhone-App: Friendly-Auswahl als eigenes Blatt
„Friendly“ öffnet Kategorien und Challenges in einem eigenen Blatt, „Zufällig“ und „Senden“ stehen fest unten. Die Liste ist nicht mehr im Popup eingezwängt. Kommt auf der Karte währenddessen eine Anfrage, geht das Blatt zu.
Commit `80748ca`. Kein TestFlight-Build.
Tests: iOS 219 ohne Fehler (3 übersprungen), UI-Test `R10Shots` (Karte, Anfrage, Fremder, Freundesliste) am iPhone 17 Pro und SE, Bilder in `TestHarness/shots_design_friendly`.
Nicht geprüft: auf einem echten iPhone.
Angepasst: [Design-Regeln](komponenten/design-ios.md).

## [2026-12-24] feature | iPhone-App: Shop als Schaukarte
Der Shop zeigt das Sticker-Paket groß als Tüte mit herausschauenden Stickern, dazu die Chance auf seltene und den Album-Stand. Reichen die Coins nicht, führt „Coins holen“ zu den Aufgaben. Im Fenster nach dem Kauf überdecken sich die Sticker nicht mehr.
Commit `0ecb79c`. Kein TestFlight-Build.
Tests: iOS 219 ohne Fehler (3 übersprungen), UI-Test `R9Shots` (Kauf, Album, Aufgaben) am iPhone 17 Pro und SE (Deutsch, Englisch, größte Schrift), Bilder in `TestHarness/shots_design_shop`.
Nicht geprüft: auf einem echten iPhone, „Bewegung reduzieren“.
Angepasst: [Design-Regeln](komponenten/design-ios.md).

## [2026-12-24] feature | iPhone-App: Login und Onboarding mit 3D-Figuren
Statt Symbolen im gelben Kreis stehen Figuren auf der Bühne (`HeroStage.swift`): Sir Brecht, Ragnar und Lyra beim Login, im Onboarding Karte mit Radar, Duell und Stufen der Trophy Road. Auf der Datenschutz-Seite stehen Link und Altersschalter fest unten.
Commit `f6760b2`. Kein TestFlight-Build.
Tests: iOS 218 ohne Fehler (3 übersprungen, vor den letzten Layout-Korrekturen), UI-Tests `R8Shots` am iPhone 17 Pro und SE (Deutsch, Englisch, größte Schrift), `testGP01`, `testGP02`, `testSF06` bestehen. GP01 und GP02 prüfen jetzt den Menü-Knopf statt „Spieler in meiner Nähe“, das hing daran, ob gerade jemand online ist.
Nicht geprüft: auf einem echten iPhone (3D-Figuren), „Bewegung reduzieren“.
Angepasst: [Design-Regeln](komponenten/design-ios.md).

## [2026-12-24] feature | iPhone-App: Challenge-Erklärung und Countdown mit Figuren
Vor jeder gemessenen Challenge stehen sich beide Figuren gegenüber. Im Countdown rücken sie mit jeder Sekunde zusammen, die Zahl wird gelb, orange, rot, dann „LOS!“ mit Vibration. Die Schüttel-Challenge zählte danach noch einmal 3 s herunter, das ist weg.
Commits `9688ca4`, `b7a0a82`. Kein TestFlight-Build.
Tests: iOS 218 ohne Fehler (3 übersprungen), UI-Test `R7Shots` am iPhone 17 Pro und SE mit größter Schrift, zwei Sichtprüfungen (`TestHarness/shots_design_intro`).
Nicht geprüft: im echten Battle mit Gegner, auf einem echten iPhone (3D-Figuren, Vibration), „Bewegung reduzieren“.
Angepasst: [Design-Regeln](komponenten/design-ios.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [App-Stolperfallen](stolperfallen/app-swift.md), [Test-Setup](stolperfallen/test-setup.md).

## [2026-12-24] feature | iPhone-App: Einstellungen und „Hinzufügen“ im Spiel-Look
Statt der iOS-Listen jetzt dunkle Glas-Karten mit Gelb (`GameRows.swift`), auch in Blockierliste, QR-Einladung und Scanner. Die Sichtbarkeit wählt man in den Einstellungen mit denselben Karten wie im Onboarding. Karte am iPhone SE mit größter Schrift nicht mehr angeschnitten.
Commits `13f1dde`, `dfabe5a`. Kein TestFlight-Build.
Tests: iOS 217 ohne Fehler (3 übersprungen), UI-Test `testSF03` (Sichtbarkeit am Server gespeichert) besteht, Sichtprüfung am iPhone 17 Pro und SE mit größter Schrift, auf Englisch vor den letzten Korrekturen (`TestHarness/shots_design_einst`).
Nicht geprüft: Scanner mit echter Kamera, AirDrop, Blockierliste mit Einträgen.
Angepasst: [Design-Regeln](komponenten/design-ios.md); [Karte](systeme/karte.md), [App-Stolperfallen](stolperfallen/app-swift.md) und [iOS-App](komponenten/ios.md) geprüft, keine Regel geändert.

## [2026-12-24] feature | iPhone-App: gemeinsame Kopfzeile, Menü mit Namen
`GameHeader` in Shop, Aufgaben, Sticker, Figur, Trophy Road und Rangliste: Titel links, Coins und Schließen rechts. Im Menü an der Münze steht unter jedem Symbol der Name, der Trophäen-Knopf auf der Karte hat einen Pfeil. PR #191 (einheitliches Design) ist in `main`. Kein TestFlight-Build.
Tests: iOS 217 ohne Fehler (3 übersprungen), Sichtprüfung am iPhone 17 Pro und SE, auch mit großer Schrift; Englisch nur Menü und Figur.
Angepasst: [Design-Regeln](komponenten/design-ios.md).

## [2026-12-24] feature | iPhone-App: einheitliches Design (Knöpfe, Schrift, Ecken, große Schrift, iPhone SE)
Ein Knopf-Stil, acht Schriftstufen (nichts unter 11 pt), vier Eckenradien, Hauptknopf überall gelb, Anfrage als dunkle Spielkarte, Aufgeben mit Nachfrage. Texte und Knöpfe bleiben am iPhone SE und mit „Größerer Text“ sichtbar.
Commits `79e4df1`, `692846a`, `9eef7e9`, `3c34ee1`, `82841d3`, `dcf7b8c`, `75c8ce7`. Kein TestFlight-Build.
Tests: iOS 217 ohne Fehler (3 übersprungen). Vier Sichtprüfungen am iPhone 17 Pro und SE (`TestHarness/shots_design_schrift/BERICHT.md`).
Nicht am Bildschirm geprüft: Lautstärke, Sprint, Kamera, Voting, Hotspot-Einchecken, Freundesprofil, Sicherheitsmenü, Blockierliste, QR, Ladebildschirm.
Angepasst: [Design-Regeln](komponenten/design-ios.md) (neu: kleines iPhone und große Schrift), [iOS-App](komponenten/ios.md), [Karte](systeme/karte.md); übrige Seiten gegen die Commits geprüft, keine Regel geändert.

## [2026-12-23] wiki | Messwerte und Rückkehr-Karte lokal geprüft
Lokales Test-Backend (H2, gleicher Stand wie das Repo), zwei Testspieler per WebSocket, ohne App: Reaktions-Test und Shake im Friendly. Vier Zeilen in `battle_metric`, Art und Werte richtig, 99 999 beim Schütteln auf 8000 begrenzt.
Rückkehr-Karte mit lokalem Dashboard: leer („–“) und mit Beispielzahlen richtig, bei 1280 und 390 px Breite ragt nichts hinaus, keine Konsolenfehler.
Nicht geprüft: ein echter Messwert live (seit dem Deploy kein Battle, letztes Nr. 444 vom 10.12.), die Karte live mit Login.
Angepasst: [Offene Punkte](offene-punkte.md).

## [2026-12-23] build | `2612231920` – Sichtbarkeit, Tageslimit, Mutproben nur bei Freunden (19:20)
Von `feature/build-vorbereitung` (PR #188). Kein Deploy nötig, der Server ist seit 18:14 so weit. Hochgeladen, Verarbeitung bei Apple nicht abgewartet, der Gruppe „Schule“ nicht zugewiesen.
Tests: iOS 217 ohne Fehler (3 übersprungen), Sichtbarkeit am lokalen Server in drei Stufen. Den Simulator-Test hat Basti bestätigt, im lokalen Test-Backend war dazu nichts gespeichert.
Warnungen beim Upload: iOS-27-SDK ab April 2027 Pflicht; für `MapLibre.framework` fehlen Symbole (Abstürze darin sind schwerer lesbar).
Angepasst: [Überblick](ueberblick.md), [Offene Punkte](offene-punkte.md), [Liga und Trophäen](systeme/liga-trophaeen.md), [Battle-Ablauf](systeme/battle-ablauf.md), [Aufgaben und Events](systeme/aufgaben-events.md).

## [2026-12-23] fix | iOS vor dem nächsten Build: Mutproben bei Fremden, Hotspot-Bonus, Tester-Text
`2db92a9`: Mutproben stehen nur noch bei Freunden zur Auswahl; „der Erste bekommt +0 extra!“ entfällt, solange der Bonus abgeschaltet ist. `cf9b6ec`: Tester-Text neu (Kopfgeld, Chaos-Stunde und Riss-Wächter raus).
Tests: iOS 217 ohne Fehler (3 übersprungen). Nicht geprüft: beide Änderungen im Simulator angesehen. Noch kein TestFlight-Build.
Angepasst: [Battle-Ablauf](systeme/battle-ablauf.md), [Aufgaben und Events](systeme/aufgaben-events.md), [Offene Punkte](offene-punkte.md).

## [2026-12-23] deploy | Backend und Dashboard `fa789dc` (Messwerte, Rückkehr, X-App-Features)
Backend 18:14, Dashboard 18:15, von `feature/messwerte` (PR #186). Backup davor: `challengr-20261223-1812-vor-messwerte.sql.gz`. Beim Bauen liefen 312 Backend-Tests ohne Fehler (1 übersprungen).
Geprüft: beide Pods laufen, keine Fehler im Log, Tabelle `battle_metric` samt Index und Eindeutigkeit da, `/q/health` und `/api/ranks` 200, Admin-Endpunkte ohne Login 401, vier Rechtsseiten gleich dem Repo.
Nicht geprüft: ein echter Messwert in der Tabelle, Rückkehr-Karte mit Login.

## [2026-12-23] feature | Schutz Etappe B, Punkt 8: Messwerte, Rückkehr, X-App-Features
Server `c23592d`, `c5c0b73`, `69f809d`; Dashboard `b770c8a`; Datenschutzseite `9379134`; Header in beiden Apps `5ec74be`. Neue Tabelle `battle_metric`. Noch nichts ausgerollt.
Tests: Backend 312 (1 übersprungen), davon schlug einer im Gesamtlauf fehl und lief danach durch (siehe [Offene Punkte](offene-punkte.md)); iOS 215 (3 übersprungen),
`TokenStoreTests` braucht einen Lauf mit Code-Signierung; Android-Unit-Tests ohne Fehler. Nicht geprüft: Header der echten App gegen einen Server, Tabelle auf Postgres, Dashboard mit echten Daten
(mit erfundenen Zahlen angesehen, danach „Rückkehr“ in eine eigene Karte gesetzt und nur noch gebaut).
Angepasst: [Battle-Ablauf](systeme/battle-ablauf.md), [Real-Life](systeme/real-life-challenges.md), [Dashboard](komponenten/dashboard.md), [iOS](komponenten/ios.md), [Sicherheit](komponenten/sicherheit.md).

## [2026-12-23] fix | Sichtbarkeit: Speicherfehler, kleine Schirme, deutsche Berechtigungstexte
`b9424a7`, gefunden beim Ansehen auf iPhone SE und Android-Emulator (auch kleiner Schirm und große Schrift). Fehlertext steht jetzt direkt über dem Knopf,
iOS-Seitenpunkte liegen frei, Android-Seiten beginnen oben, Statusleiste und inaktiver Knopf auf Android lesbar, Standort-Dialog auf Deutsch.
Geprüft: UI-Tests SF03, SF05, SF06, GP01, GP02 und vier Bildtests am iPhone SE, Android 6 Tests, Server in allen drei Stufen mit Freundin und Fremdem (lokal).
Nicht geprüft: Android nach echtem Login (Einbindung der Frage, erfolgreiches Speichern), große Schrift auf iOS (die App nutzt feste Größen).
Angepasst: [Offene Punkte](offene-punkte.md), [Android](komponenten/android.md), [Test-Setup](stolperfallen/test-setup.md), [App (Swift)](stolperfallen/app-swift.md).

## [2026-12-23] deploy | Dashboard `279f268` (Datenschutzseite)
Um 11:22 ausgerollt, nur Dashboard, kein Backup nötig. Geprüft: neuer Pod läuft, `/datenschutz.html` und `/privacy.html` live gleich dem Repo, Startseite 200, `/api/admin/erd` ohne Token 401.

## [2026-12-23] deploy | Backend `a3564bb` (Sichtbarkeit in drei Stufen)
Um 11:17 ausgerollt, von `feature/sichtbarkeit`. Neue Spalte `player.map_visibility`, Backup davor: `challengr-20261223-1114-vor-sichtbarkeit.sql.gz`.
Geprüft: Pod läuft, keine Fehler oder Warnungen im Log, Spalte da, alle 22 Spieler noch ohne eigene Wahl, `/q/health` und `/api/ranks` 200, Sichtbarkeit und nearby ohne Login 401.
Beim Wechsel des Pods kurz 502. Nicht geprüft: Umschalten mit Login am Live-Server.

## [2026-12-23] feature | Schutz Etappe B, Punkt 6: Sichtbarkeit wählen, Alter ab 14 ohne Ausnahme
Server `a3564bb`, iOS `03b4b2c`, Android `0f2ebf2`, Datenschutzseite `9502a3f`. Entscheidung (Basti): bestehende Spieler einmal fragen, keine Vorauswahl.
iOS-Onboarding kommt jetzt vor der Karte, damit vor der Wahl kein Standort geschickt wird. Texte von 50 m auf 100 m korrigiert.
Tests ohne Fehler: Backend 308 (1 übersprungen), iOS 214 (3 übersprungen), Android 6, UI-Tests SF03, SF05, SF06, GP01, GP02 (auch Englisch angesehen).
Nicht geprüft: Android-Bildschirme, kleine iPhones und große Schrift, „Nur Freunde“ auf der Karte eines zweiten Geräts. Noch kein TestFlight-Build, Dashboard noch nicht deployt.
Angepasst: [Karte](systeme/karte.md), [Battle-Ablauf](systeme/battle-ablauf.md), [Sicherheit](komponenten/sicherheit.md), [Offene Punkte](offene-punkte.md).

## [2026-12-23] feature | Schutz Etappe B, Punkt 7: Tageslimit der Liga in der iOS-App
Anzeige unter der Spielart-Auswahl, in der Anfrage und im Ergebnis („Ohne Wertung“), dazu im Kampf-Verlauf bei Siegen ohne Trophäen. Deutsch und Englisch.
211 App-Tests ohne Fehler (3 übersprungen), neu `RatedLimitTests`. Im Simulator mit lokalem Backend angesehen: Auswahl mit 3, 1 und 0 freien Battles, Anfrage mit 1 und 0, Ergebnis als Demo.
Nicht geprüft: ein echt gespieltes viertes Battle und der Eintrag im Kampf-Verlauf. Noch kein TestFlight-Build.
Angepasst: [Liga und Trophäen](systeme/liga-trophaeen.md), [Offene Punkte](offene-punkte.md), [Überblick](ueberblick.md), [Test-Setup](stolperfallen/test-setup.md).

## [2026-12-23] deploy | Dashboard `9c511df` (Handy: Menü und Datenmodell)
Um 10:11 ausgerollt, nur Dashboard, kein Backup nötig. Geprüft: neuer Pod läuft, Live-Build = lokaler Build, alle elf Seiten 200, `/api/admin/erd` ohne Token 401, 9 Tests grün, Maße im Browser mit erfundenen Daten (390 und 1440 px). Nicht geprüft: echtes Handy.

## [2026-12-23] deploy | Backend `3606626` (Tageslimit in der Liga)
Um 10:09 ausgerollt (PR #182), 301 Backend-Tests, kein Fehler (1 übersprungen). Keine neuen Tabellen/Spalten, daher kein eigenes Backup.
Geprüft: Pod läuft ohne Fehler oder Warnung im Log, `/q/health` 200, `/api/league/rated-left/…` ohne Login 401. Beim Wechsel des Pods antwortete die API kurz mit 502.
Nicht geprüft: Abfrage mit Login und ein echtes viertes Battle in der App.

## [2026-12-23] fix | Dashboard am Handy: Menü und Datenmodell
Aktiver Menüpunkt rollt ins Bild, Datenmodell zeigt die Bereiche untereinander in voller Breite. Siehe [Dashboard](komponenten/dashboard.md).

## [2026-12-23] feature | Schutz Etappe B, Punkt 7: Tageslimit in der Liga (nur Server)
Höchstens 3 gewertete Liga-Battles pro Paar und Tag, danach keine Trophäen, Coins, Stufe oder Sticker. Neu: `rated`/`ratedLeft` in den Battle-Nachrichten und
`GET /api/league/rated-left/{gegnerId}` für die Anzeige vorher. Keine neue Spalte. Tests `RatedLimitTest`. Die Anzeige in der App fehlt noch.
Voller Lauf: 301 Tests, 1 Fehler (`BanTest`, 3-s-Zeitlimit bei ausgelastetem Rechner), einzeln wiederholt grün.
Angepasst: [Liga und Trophäen](systeme/liga-trophaeen.md), [Battle-Ablauf](systeme/battle-ablauf.md), [Offene Punkte](offene-punkte.md).

## [2026-12-23] deploy | Dashboard `668d1b4` (komplett neues Aussehen)
Um 09:40 ausgerollt, nur Dashboard, kein Backup nötig. Geprüft: Live-Build = lokaler Build, alle elf Seiten 200, `/api/admin/erd` ohne Token 401. Nicht geprüft: Ansicht mit Login, Druckansicht beim Feedback. Noch schwach: Datenmodell am Handy zu breit, aktiver Menüpunkt am Handy oft außerhalb des Sichtbaren.

## [2026-12-23] feature | Dashboard komplett neu gestaltet
Alle elf Seiten hell statt dunkel: rote Seitenleiste, weiße Karten, schräger gelber Kopf mit Figuren, Plakat-Schrift, Siegertreppe der Figuren, Stempel für offene Meldungen. Übersicht neu geordnet, Karte unter Orte hell. Geprüft im Browser mit erfundenen Daten (1440 und 420 px). Siehe [Dashboard](komponenten/dashboard.md).

## [2026-12-23] deploy | Backend `866f32a` (Schutz Etappe A, Schritt 5)
Um 09:06 ausgerollt, 293 Backend-Tests, kein Fehler (1 übersprungen). Keine neuen Tabellen/Spalten, daher kein eigenes Backup (nächtliches vom 23.12. im Volume geprüft).
live-check ok: Pod läuft ohne Fehler im Log, Endpunkte wie erwartet. Noch nicht geprüft: die echte App gegen die neuen Regeln, seit dem Start gab es noch kein Battle.

## [2026-12-23] feature | Schutz Etappe A, Schritt 5: Regeln fürs Herausfordern von Fremden
Nur noch bis 400 m (gerundete Position) und nur sichtbare, aktive Spieler, 20 Anfragen an Fremde pro Stunde, 10 min Pause nach einer Ablehnung,
Mutproben nur unter Freunden; Freunde und Übungs-Bot ausgenommen. Nur Server, Commits `0afd61f` und `866f32a`, Tests `StrangerRulesTest`.
Schritte 1–4 per PR #180 in `main`. Angepasst: [Battle-Ablauf](systeme/battle-ablauf.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [Sicherheit](komponenten/sicherheit.md).

## [2026-12-23] deploy | Dashboard `0837967` (Feinschliff)
Um 08:59 ausgerollt, nur Dashboard, kein Backup nötig. Geprüft: neuer Pod läuft, Live-Build = lokaler Build, Seiten 200, `/api/admin/erd` ohne Token 401. Nicht geprüft: Ansicht mit Login.

## [2026-12-23] feature | Dashboard-Feinschliff
Datenmodell startet eingepasst, Meilensteine und „Heute“ in der Roadmap rücken bei Platzmangel eine Zeile tiefer, Kennzahlen auf Spieler, System und Datenmodell als dieselbe Leiste wie auf der Übersicht. Geprüft im Browser mit erfundenen Daten (1440, 1000, 420 px, alle Zoomstufen der Roadmap). Siehe [Dashboard](komponenten/dashboard.md).

## [2026-12-23] deploy | Dashboard `eb5cfd3` (neue Optik)
Um 08:52 ausgerollt, nur Dashboard, Backend unverändert, daher kein Backup. Geprüft: neuer Pod läuft ohne Fehler im Log, Live-Build = lokaler Build, Seiten und Figurenbilder 200, `/api/admin/erd` ohne Token 401. Nicht geprüft: Ansicht mit Login.

## [2026-12-23] feature | Dashboard-Optik überarbeitet
Seitenleiste mit Gruppen statt Kopfleiste, Übersicht neu geordnet, Porträts der Spielfiguren, Rangfarben, Farben im Bordeaux der App; am Handy läuft die Top-10-Tabelle nicht mehr aus dem Bild. Commit `c6f2c37`, nach `main` gemergt. Noch schwach: Datenmodell startet bei 100 % statt eingepasst, im Roadmap-Zeitstrahl überlappen zwei Meilensteine, Kennzahlen auf Spieler/System/Datenbank sehen anders aus als auf der Übersicht. Siehe [Dashboard](komponenten/dashboard.md).

## [2026-12-23] deploy | Backend `1b0cb6d` (Schutz Etappe A, Schritte 1–4)
Um 08:57 ausgerollt, 286 Backend-Tests grün (1 übersprungen). Keine neuen Tabellen/Spalten, daher kein eigenes Backup (nächtliches vom 23.12. im Volume).
live-check ok: Pod läuft ohne Fehler im Log, abgeschaltete Challenges sind weg, persönliche Endpunkte ohne Token 401, niemand trägt das Kopfgeld.

## [2026-12-23] feature | Schutz Etappe A (nur Server), Schritte 1–4
Aus dem Projekt-Review, Entscheidungen von Basti vom 23.12.
1. Battle-Regeln: nur Nachrichten passend zu Modus und Challenge, Abstimmung entfernt, Obergrenzen für Messwerte ([Battle-Ablauf](systeme/battle-ablauf.md)).
2. Verlauf, Serie, Punkte, Figuren und Rekorde nur noch fürs eigene Konto ([Sicherheit](komponenten/sicherheit.md)).
3. Fremde Positionen auf rund 100 m gerundet, auch beim Filtern und bei Bewegungsmeldungen ([Karte](systeme/karte.md)).
4. Abgeschaltet: Check-In-Spot, zwei Mutproben, Bonus für den Ersten; pausiert: [Kopfgeld](systeme/kopfgeld.md), [Chaos-Stunde](systeme/chaos-stunde.md);
   Sprint nur noch im Friendly ([Real-Life-Challenges](systeme/real-life-challenges.md)).

## [2026-12-21] deploy | Backend + Dashboard `ef808c0` (Datenmodell-Seite)
Beide um 11:35 ausgerollt, 267 Backend-Tests grün. Mit dabei seit dem Deploy vom 10.12.: `PushToken.platform` mit Länge 10 (`9df242a`), Datenschutz-Text Android-Push (`53d0853`). Keine neuen Tabellen/Spalten, daher kein Backup. live-check: Pods laufen, keine Fehler im Log, der DDL-Fehler zu `push_token.platform` ist weg, `/api/admin/erd` ohne Token 401, `/erd` 200.

## [2026-12-21] feature | Dashboard-Datenmodell neu
`/erd` zeigt alle 30 eigenen Tabellen statt 7, gruppiert nach Bereich, mit Zeilenzahl, echten und logischen Beziehungen, Hover, Seitenleiste mit Spalten/Verweisen/Inhalt, Suche, Zoom. Mermaid vom CDN entfällt. Backend: `AdminErdResource` liest die Tabellen aus den JPA-Entitäten, maskiert Bytes/Tokens in der Vorschau, Test `AdminErdTest`. Siehe [Dashboard](komponenten/dashboard.md).

## [2026-12-21] werkzeug | Live-DB in DBeaver
DBeaver-Verbindung über `scripts/db-tunnel-start.sh` (Port 15432), schreibgeschützt, Passwort aus Bitwarden; ERD nur mit Challengr-Tabellen sinnvoll, wenige echte Fremdschlüssel (battle, challenges, player_item). Siehe [Befehle](befehle.md).

## [2026-12-14] wiki | Wiki gegen das Schul-FSD vervollständigt
Für das Sprint-Review alle Punkte aus `docs/projekt/FSD.md` (Stand 28.09.) ins Wiki gebracht, Fakten aus dem Code (Datei:Zeile), nicht aus dem FSD.
Neu: [Battle-Ablauf](systeme/battle-ablauf.md), [Real-Life-Challenges](systeme/real-life-challenges.md), [Karte](systeme/karte.md),
[Freunde, Profil und Badges](systeme/freunde.md), [FSD-Abgleich](fsd-abgleich.md) (Tabelle, „FSD veraltet“, „nur im Wiki“).
Ergänzt: [iOS](komponenten/ios.md) (iOS 17.6, Einstellungen, Sounds, Benachrichtigungen, Reconnect), [Dashboard](komponenten/dashboard.md)
(Spieler, Challenges, ERD), [Befehle](befehle.md) (Deploy bricht bei rotem Test ab, `SKIP_TESTS=1`). Korrigiert: Backend Java 21 statt 25
([Backend](komponenten/backend.md), `CLAUDE.md`), FSD-Datum in [Quellen](quellen.md). Beim Abgleich gefunden: Check-in ohne Ziel ist kein normales Battle,
Foto-Beweis auf dem Server abgeschaltet, Position geht per REST (FSD-4-s-Abfrage stimmt), Shake-Text sagt 5 s statt 10 s.

## [2026-12-10] wiki | Wiki-Ansicht zum Herzeigen
`scripts/wiki-ansicht.mjs` baut aus `docs/wiki/` eine einzelne HTML-Seite: Netz-Graph aller Seiten nach Art gefärbt (Verweise ohne Index),
Seitenleiste mit Suche, Lesebereich mit Stand, Code-Pfaden und Rückverweisen, Challengr-Farben. Veröffentlicht als privates Claude-Artifact
„Challengr-Wiki“. Angepasst: [Befehle](befehle.md).

## [2026-12-10] wiki | Skills für wiederkehrende Abläufe (Etappe 4b)
Neu in `.claude/skills/`: `ios-release` (Reihenfolge App vs. Backend, Tests, `upload-testflight.sh`, Tester-Text, `doku-pfleger`), `deploy`
(Backup prüfen, `deploy-cloud.sh`, `live-check`), `feature-beide-plattformen` (Backend → iOS → Android, `X-App-Platform`, Nachrichtentypen,
Selbsttest iPhone + Android) und `android-release` als Gerüst (Play noch nicht bereit). Jeder Skill nennt die Grenzen (Rückfrage vor Push, Merge,
Deploy, Uploads; Live-DB nur lesen; keine Secrets; Schule nicht nennen) und verlinkt ins Wiki statt Inhalte zu doppeln. Angepasst: [Befehle](befehle.md),
`docs/AGENTEN.md` (Abschnitt „Skills“), Plan `docs/projekt/LLM-Wiki-Plan.md` (Etappe 4 erledigt).

## [2026-12-10] wiki | Helfer-Agenten können Android (Etappe 4a)
`test-laeufer` führt Android-Unit-Tests aus (`./gradlew :app:testDebugUnitTest`, Zahlen aus den JUnit-XML-Berichten), `ui-pruefer` macht Screenshots
im Emulator `Pixel_10` per `adb` (nie Passwörter, Bildschirme hinter dem Login erst nach eigenem Login des Nutzers), `sim-vorbereiter` hat die Variante
„iPhone + Android“: echte iOS-App im Simulator „iPhone 17 Pro“ + Emulator, beide am Live-Server, weil die Android-App kein lokales Backend kennt.
Beide neuen Abläufe einmal echt ausprobiert (Tests, Emulator-Screenshot). Angepasst: [Befehle](befehle.md), [Test-Setup](stolperfallen/test-setup.md),
`docs/AGENTEN.md`, Plan `docs/projekt/LLM-Wiki-Plan.md` (Etappe 4). Nächstes: Etappe 4b (Skills).

## [2026-12-10] wiki | Reihenfolge beim Veröffentlichen klargestellt (Fehler A4 der Nachmessung)
Die Nachmessung (`docs/wiki-test/vergleich.md`) fand bei A4 „erst App, dann Backend“ für eine neue Figur. Richtig ist: Figuren, Skins und
Sticker erst Backend, dann App; nur neue Challenges und Nachrichtentypen erst App, dann Backend. Regel steht jetzt auf
[Figuren-Stufen](systeme/figuren-stufen.md) und [Figuren und 3D](stolperfallen/figuren-3d.md), [Sticker und Skins](stolperfallen/sticker-skins.md)
und [TestFlight](stolperfallen/testflight.md) verweisen aufeinander, dazu [iOS](komponenten/ios.md) und die Index-Zeilen. `projekt/FSD-LLM-Wiki.md`
in [Quellen](quellen.md) eingetragen.
Kontrolle: A4 neu gemessen (Lauf `2026-12-10-nachher-fix`), jetzt richtig mit 5/5 Punkten, Reihenfolge „Backend vor App“ genannt.

## [2026-12-10] wiki | Pflege automatisiert (Etappe 2)
`node scripts/pruefen.mjs doku` meldet jetzt auch veraltete Seiten (`code:` seit dem `stand`-Commit geändert), Seiten ohne eingehenden Link
und fehlendes Frontmatter; `stand` darf eine Uhrzeit haben. `doku-pfleger` hat einen Pflegelauf. Geprüft: [App/Swift](stolperfallen/app-swift.md)
(nach `810406c` noch richtig), [Befehle](befehle.md). Links ergänzt auf [Liga](systeme/liga-trophaeen.md), [Sticker](systeme/sticker.md),
[App/Swift](stolperfallen/app-swift.md), [Backend](komponenten/backend.md), [TestFlight](stolperfallen/testflight.md), [Überblick](ueberblick.md).
Plan: `docs/projekt/LLM-Wiki-Plan.md`.

## [2026-12-10] wiki | Branches zusammengeführt
PR #177 (`feature/karte-weniger-popups` → `main`) gemergt, danach `main` in `feature/android` geholt (Konflikt in `PROJEKT_STAND.md`: Verweis-Datei behalten)
und Android + Wiki per PR nach `main`. Seiten: [Überblick](ueberblick.md), [Deployment](komponenten/deployment.md), [Offene Punkte](offene-punkte.md).

## [2026-12-10] build | `2612101340` – Karte mit weniger Pop-ups (13:40)
Nur App, `810406c` auf `feature/karte-weniger-popups` (dort noch in `PROJEKT_STAND.md`/`CHRONIK.md` eingetragen, `cb5fcd6`). Herausfordern direkt im Spieler-Popup
(Liga-Kacheln senden sofort, Friendly klappt Kategorie + Challenge + Senden auf), gesendete Anfrage als weiße Leiste über der Münze, Einchecken per Tipp auf den Hotspot
(Raute mit Fahne, Hinweis „TIPPEN“), Spieler-Kapsel links oben als Knopf, Profil-/Freund-Knopf neu ausgerichtet. Tester-Text angepasst.
Seiten: [Überblick](ueberblick.md), [Offene Punkte](offene-punkte.md).

## [2026-12-10] wiki | Wiki angelegt (Etappe 1 des LLM-Wiki-Plans)
`docs/PROJEKT_STAND.md`, `docs/STOLPERFALLEN.md` und `docs/regeln/` auf Seiten in `docs/wiki/` verteilt, `CLAUDE.md` als Schema umgebaut.
Die alten Dateien sind kurze Verweise, ihr letzter Inhalt liegt in `git log`. Plan: `docs/projekt/LLM-Wiki-Plan.md`.

## [2026-12-10] deploy | Backend `8fd681b` (Push für Android über FCM)
Nachgetragen aus dem Projektstand, Details in der Chronik. Seiten: [Überblick](ueberblick.md), [Backend](komponenten/backend.md).

## [2026-12-04] fix | Bann und Freunde (live 16:20 bzw. 16:35)
Nachgetragen aus dem Projektstand (stand nicht in der Chronik).
- Bann: Der Bann-Filter griff nie (Pfad mit „/“ vorne), Gesperrte kamen an alle REST-Endpunkte außer Freunde/Quests; jetzt gesperrt bis auf Konto löschen.
  Entbannen erst in Keycloak, dann in der DB (sonst bei Keycloak-Ausfall für immer gesperrt), Bann ohne Grund gab 500. WebSocket: der Bann trennt die offene Verbindung. Test `BanTest`. Live-check grün.
- Freunde: erledigte Anfragen lassen sich nicht mehr erneut annehmen (sonst nach dem Entfernen ohne Zustimmung wieder befreundet), Anfrage an sich selbst 400 statt 500.
  Neue Tests `FriendsTest`, `ShopTest`, `ProfileTest`; Abdeckung 79 % → 84 % Zeilen, 253 Tests.
Seiten: [Sicherheit](komponenten/sicherheit.md), [Offene Punkte](offene-punkte.md).

## [2026-12-02] feature | Riss-Wächter ausgebaut, Roadmap, Lasttest (PR #172)
Nachgetragen aus dem Projektstand. Riss-Wächter raus (`ce6948b`), Roadmap im Dashboard (`f872ea2`), Lasttest mit 1000 Bots (`f3a0dfd`, `docs/PERFORMANCE.md`).
Roadmap live abgeglichen (~13:40): 30 neue Stories, 26 Dokumente; Story „Riss-Wächter ausbauen“ auf Wunsch gelöscht und aus `roadmap-start.json` genommen (`33c39d6`). PR #173.
Seiten: [Riss-Wächter ausgebaut](entscheidungen/riss-waechter-ausgebaut.md), [Dashboard](komponenten/dashboard.md).
