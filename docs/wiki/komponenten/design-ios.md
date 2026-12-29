---
titel: Design-Regeln der iPhone-App
stand: 2026-12-29 20:12
code:
  - Swift/Challengr/Challengr/Views/GameTypography.swift
  - Swift/Challengr/Challengr/Views/GameButtonStyle.swift
  - Swift/Challengr/Challengr/Views/GamePrimaryButton.swift
  - Swift/Challengr/Challengr/Views/GameStyle.swift
  - Swift/Challengr/Challengr/Views/GameHeader.swift
  - Swift/Challengr/Challengr/Views/GameRows.swift
  - Swift/Challengr/Challengr/Views/MapMainMenu.swift
  - Swift/Challengr/Challengr/Views/ChallengeDuelStage.swift
  - Swift/Challengr/Challengr/Views/ChallengeLive.swift
  - Swift/Challengr/Challengr/Views/CompassRose.swift
  - Swift/Challengr/Challengr/Views/HeroStage.swift
  - Swift/Challengr/Challengr/Views/HintedScrollView.swift
  - Swift/Challengr/Challengr/Views/StickerPackShowcase.swift
  - Swift/Challengr/Challengr/Views/FriendlySheet.swift
  - Swift/Challengr/Challengr/Views/GameEmptyState.swift
  - Swift/Challengr/Challengr/Views/PlayerSafetyMenu.swift
  - Swift/Challengr/Challengr/Views/StoryView.swift
  - Swift/Challengr/Challengr/Views/LeaderboardView.swift
  - Swift/Challengr/Challengr/Views/TrophyRoadView.swift
  - Swift/Challengr/Challengr/Views/QuestsView.swift
quellen: [Sichtprüfungen vom 23. und 24.12. in TestHarness/shots_design_knoepfe/BERICHT.md und TestHarness/shots_design_schrift/BERICHT.md, Bilder zu Einstellungen und Hinzufügen in TestHarness/shots_design_einst (außerhalb des Repos)]
---

# Design-Regeln der iPhone-App

Neue Bildschirme nehmen die Bausteine von hier, keine eigenen Zahlen für Schrift, Ecken oder Knöpfe. Teil von [iOS-App](ios.md).

## Knöpfe
- **Eckig mit dunkler Unterkante = drückbar**, Kapsel = nur Hinweis (Rang, Zähler, Modus).
- **Gefüllt = Hauptaktion**, eine pro Bildschirm, immer **Gelb**. **Umriss (`quiet: true`) = Nebenaktion** (Abbrechen, Ablehnen, Aufgeben).
- **Grün** nur für „Annehmen“ und „Geschafft“. Weiße Schrift nur auf Rot, auf Gelb und Grün ist sie zu schwach.
- Tippfläche mindestens 44 pt.
- Bausteine: `GamePrimaryButton` (groß), `GamePillButton` (klein, mit Symbol), `GameRoundButton.close` / `.back` (Kopfzeile),
  `GameButtonStyle` für eigene Knöpfe, `GameTileStyle` für ganze Kacheln.
- Eine laufende Challenge verlässt man nur über `ChallengeSurrenderButton`, der nachfragt.

## Kopfzeile und Menü
- Fenster nehmen `GameHeader`: Titel links in Großbuchstaben, rechts Coins (nur wo man sie braucht), Zusatz-Knöpfe, ganz außen Schließen. Er steht fest über der `ScrollView`.
  Benutzt in Shop, Aufgaben, Sticker, Figur, Trophy Road, Rangliste, Einstellungen, Blockierte Spieler, Hinzufügen, QR-Einladung, QR-Scanner, Friendly, Story und Spieler melden. Ausnahme: Das Profil hat seine zwei Reiter als Kopfzeile.
- Menü an der Münze (`MapMainMenu`): Symbol und Name. WENN ein Eintrag dazukommt oder ein Name länger wird, DANN am SE und auf Englisch prüfen, ob sich die Namen im Bogen berühren.

- WENN man auf einen Eintrag tippt, solange die Kreise noch fliegen, DANN trifft der Tipp die Abdunklung. `MapMenuLayout.index(at:)` rechnet ihn dem Eintrag zu, der dort landet; nur Tipps daneben schließen das Menü.

## Vor einer Challenge
- `ChallengeIntroGate` zeigt Erklärung und Countdown als **eine** Ansicht mit `ChallengeDuelStage` (beide Figuren), sonst laden die 3D-Modelle beim Wechsel neu.
- Farben: links gelb = ich, rechts rot = Gegner. Zahl 3 gelb, 2 orange, 1 rot, „LOS!“ grün. Mit jeder Sekunde rücken die Figuren zusammen und das Licht wird stärker (`ChallengeCountdown.tension`), ohne dass sich Faust und Schild berühren. Der Ring bleibt unter „BEREIT MACHEN“.
- „LOS!“ steht 0,6 s **vor** der Challenge, nie darüber: Beim Reaktions-Test würde man sonst zu früh tippen (1 s Strafe).
- WENN „Bewegung reduzieren“ an ist, DANN kein Springen und kein Ring.

- Sicherheitshinweise gehören in `ChallengeIntro.warning`: Sie stehen in der Erklärung und bleiben im Countdown stehen (Gehör-Warnung der Schrei-Challenge).

## Laufende Challenge
- Alle gemessenen Challenges außer Kamera und Check-in-Spot nehmen `ChallengeLiveScreen` (Titel, Ansage, eigene Figur, Hinweis), in der Mitte `ChallengeTimeRing` mit `ChallengeValue`. Die Zeit zählt `ChallengeTimer`.
- Nach „LOS!“ beginnt sofort die Messung, kein zweiter Countdown. Wer mehr Vorbereitung braucht, setzt `getReadySeconds`. Ausnahme Kompass: Die ersten 10 s mit Anzeige gehören zum Spiel.
- `energy` (0 … 1) lässt Licht und Figur mit der Leistung wachsen. Letzte drei Sekunden: Gelb, Orange, Rot wie im Countdown.
- Beim Messen nur das Bild der Figur, kein 3D: Das Laden würde die Messung auf dem Haupt-Thread stören. Aus demselben Grund zeigt `MotionManager` nur jeden 6. Messwert an.
- WENN das Mikrofon misst, DANN spielt `SoundManager` nichts: „LOS!“ klingt nach und würde mitgemessen.
- WENN beim Schütteln etwas vibrieren soll, DANN nicht: Es würde als Schütteln zählen.
- WENN die Farbe selbst das Signal ist (Reaktions-Test: Rot = warten, Grün = tippen), DANN `signal`: ganzer Bildschirm in der Farbe, auf Grün und Orange dunkle Schrift.
- WENN etwas nicht zählt (Handy bewegt), DANN `isWarning`: Der Hinweis steht auf Rot. Nicht den ganzen Bildschirm färben, die Warnung kann schnell flackern.
- Zeitgefühl: Beim Zählen nichts zeigen, was sich gleichmäßig bewegt (Uhr, Ring, Puls), es wäre eine Zählhilfe.
- Messwerte in Einheiten, die man ohne Vorwissen versteht: Lautstärke „72 von 100“ (`ChallengeLive.loudnessPoints`) statt −17 dB, „Schüttel-Punkte“ statt „Shakes“. Zum Server geht weiter der Rohwert.
- Ticken und „LOS!“ (`COUNTER_01`, `COUNTER_02`) müssen kürzer als 1 s sein, sonst überlagern sie sich (Unit-Test). Der lange Originalton steht in der Git-Geschichte.
- Nach der Messung wartet man mit dem eigenen Wert auf den Gegner, nach 5 s kommt „Zurück zur Map“ (`ChallengeWaitingFooter`).
- Auflösung bei Kompass und Länder-Kompass: `CompassReveal` (gelb = ich, grün = richtig).

## Login und Onboarding
- Figuren sind der Held, kein Symbol im Kreis: `HeroStage` (Figuren von hinten nach vorne, je mit Lage, Größe, Tiefe) nimmt den Platz, den Text und Knopf übrig lassen. Hintergrund: `EntryBackground`.
- Seiten: Karte mit Radar, zwei Figuren mit Blitz, Stufen der Trophy Road (`TrophyStepsStage`, Zahlen kommen aus `GameCharacter.requirement`).
- 3D nur für die vorderen Figuren und nur auf der sichtbaren Seite (`isActive`), sonst laufen beim Blättern bis zu vier 3D-Fenster. Hinten reicht das Bild aus demselben Modell, der Wechsel fällt nicht auf.
- Datenschutz-Seite: Link zur Erklärung und Altersschalter stehen zusammen fest unten, damit beide auch am SE mit größter Schrift sichtbar sind.
- WENN Text über einem festen Block scrollt, DANN `HintedScrollView`: Er läuft unten weich aus und zeigt einen Pfeil, solange noch etwas kommt.
- Login: Lyra steht links und weit hinten, weil Brechts Schwert nach links oben zeigt und Ragnars breites Gesicht verdecken würde.
- Verläufe in flachen Ellipsen: `EllipticalGradient`, ein `RadialGradient` lässt oben und unten eine harte Kante.

## Shop
- Solange es nur ein Angebot gibt, ist es eine große Schaukarte (`StickerPackShowcase`), keine Listenzeile. Darunter `AlbumTeaser` (Album-Stand, nächste Belohnung), Tipp öffnet den Sticker-Bereich.
- WENN die Coins nicht reichen, DANN Balken, „Noch X Coins“ und „Coins holen“ (öffnet die Aufgaben) statt eines Kauf-Knopfs, der nur eine Fehlermeldung bringt.
- Die Chance auf seltene Sticker steht dabei (`StickerCollection.rareOneIn`). WENN sich die Gewichte in `StickerCatalog` ändern, DANN dort nachziehen.
- Der Sticker-Bereich zeigt dasselbe Paket als schmale Zeile; gekauft wird in beiden über `StickerPackOffer`.

## Friendly-Auswahl
- Das Spieler-Popup zeigt nur die drei Spielarten. Friendly öffnet `FriendlySheet` (Kategorien oben, Liste scrollt, „Zufällig“ und „Senden“ fest unten). Lange Listen gehören nie ins Popup.
- Vier Kategorien stehen als 2×2, drei (bei Fremden) in einer Reihe mit Symbol oben.
- WENN bei offenem Blatt eine Anfrage kommt, DANN schließt `ChallengeModePicker` das Blatt (`interrupted`), sonst läge es über der Anfrage. In der Freundesliste gibt es das nicht: Dort liegt schon das Profil über der Karte.
- WENN aus dem Blatt gesendet wird, DANN erst das Blatt zu und in `onDismiss` das Popup darunter. Ein zweiter Tipp schickt nichts mehr.

## Ergebnis-Bildschirm
- Unten `RematchBar`: „Revanche“ gefüllt, „Weiter“ als Umriss. Ohne Revanche ist „Weiter“ der gelbe Knopf. Oben rechts „Ergebnis teilen“.
- Bild zum Teilen: `ResultShareCard` (1080 × 1350, feste Schriftgrößen). Es zeigt den eigenen Namen, vom Gegner **nur die Figur, nie den Namen**, weil das Bild die App verlässt und viele Spieler minderjährig sind. Kein Ort, keine Uhrzeit.
- „Bild sichern“ im Teilen-Fenster braucht `NSPhotoLibraryAddUsageDescription`, ohne den Text stürzt die App dort ab.
- WENN zwei Knöpfe nebeneinander stehen, DANN die Zeile nur bis `large` wachsen lassen. Sonst schrumpft jeder für sich, und sie sind ungleich groß.

## Leere Zustände
- Nie nur eine graue Zeile („Noch keine …“): `GameEmptyState` zeigt Figur, einen Satz und einen Knopf zum nächsten Schritt. Standard ist die eigene Figur, bei „Üben“ der Trainings-Dummy.
- Benutzt in Profil (neuer Spieler), Freunde, „In der Nähe“, Rangliste → Freunde, Events, Sticker schenken und Sticker-Auswahl.
- WENN Daten erst laden, DANN ist eine leere Liste noch kein leerer Zustand: erst `hasLoaded` prüfen (`FriendsViewModel`), bei Fehlern „Nochmal“ anbieten. Vor dem Laden keine Zahl zeigen, eine 0 wäre falsch.
- WENN der Server gar nicht antwortet, DANN dauert der Abbruch eine Minute: Die Trophy Road zeigt nach 12 s „Nochmal“, späte Daten gewinnen trotzdem.
- Am SE sind die Figur im leeren Zustand und die Bühne im Profil (ohne Battles) kleiner, damit „Üben“ ohne Scrollen sichtbar ist.
- Der leere Zustand trägt höchstens einen gelben Knopf. Steht dieselbe Aktion schon in der Kopfzeile, dort ausblenden („Hinzufügen“ bei Freunden).
- WENN ein Knopf ein Fenster über der Karte öffnet (Üben aus dem Profil), DANN erst das Blatt schließen und in `onDismiss` öffnen (`afterProfile` in `MapView`).

## Listen und Einstellungen
- Keine iOS-`Form` und keine `List`: `GameRowGroup` (Überschrift, Glas-Karte, Satz darunter) mit `GameRowLabel` (gelbes Symbol, Text, Pfeil) und `GameRowDivider`.
  Schalter bekommen `.gameRow()`, antippbare Zeilen `GameRowButtonStyle`. Rotes Symbol (`destructive`) nur für Unwiderrufliches wie „Konto löschen“.
- Wer mich auf der Karte sieht: überall `VisibilityChooser` (Onboarding, einmalige Frage, Einstellungen).
- Auswahl mit einer Antwort: Zeilen mit Haken rechts (`ReportPlayerSheet`), kein iOS-`Picker`.
- WENN ein Blatt etwas abgeschickt hat, DANN steht die Bestätigung im selben Blatt mit „Fertig“, nicht in einem iOS-Dialog.

## Schrift
- `.gameFont(.stufe, .gewicht)`, immer die runde Schrift. Stufen (`GameTextSize`): `caption` 11, `small` 13, `body` 15, `headline` 17, `title` 20,
  `screenTitle` 24, `hero` 28, `display` 34. **Nichts unter 11 pt.** Einzelne Riesenzahlen (Countdown, Ergebnis ab 40 pt) bleiben fest.
- Wächst mit „Größerer Text“ mit, höchstens bis `xxxLarge` (`gameTypeLimit()` in `ChallengrApp.swift`).
- `.font(.game(…))` ist fest: nur für Karten-Pins und Symbole in festen Kreisen.
- Nebentext: `GameStyle.secondaryText` (Weiß mit 75 %), nicht blasser.
- WENN Text wachsen kann, DANN `minHeight` statt `height`.
- Kacheln (`GameStatTile`), Spielarten im Popup, drei Kategorien im Friendly-Blatt, Liga-Karte im Profil und Battle-Leiste wachsen nur bis `xLarge`: Dort stehen mehrere Teile nebeneinander, mehr hat keinen Platz.

## Kleines iPhone und große Schrift
- Aktionsknopf fest unten: Inhalt in eine `ScrollView`, der Knopf per `safeAreaInset(edge: .bottom)` mit deckendem Hintergrund. So liegt er nie unter dem Rand oder über Text.
- `GameScreen.isSmall` (Höhe unter 700 pt, z. B. iPhone SE): Vorschauen, Bühnen und Listen kürzer halten.
- WENN etwas beim Spielen sichtbar sein muss (Zähler, Zeit), DANN muss es ohne Scrollen passen, auch am SE mit größter Schrift (Beispiel: `counterSize` in `PushupChallengeView`).
- WENN Text in einem `TabView` mit Seiten steht, DANN keine feste Höhe: Die längste Seite liegt unsichtbar darunter und gibt die Höhe vor (`StoryView`).
- WENN Name und Zahl in einer Zeile stehen, DANN ab `xxLarge` die Zahl in die zweite Zeile, damit der Name Platz hat (`LeaderboardRowView`). Aufgaben: Die Belohnung rutscht in die Zeile des Balkens (`QuestsView`).
- WENN eine `ScrollView` ohne Kopfzeile bis oben reicht, DANN `.clipped()`, sonst läuft der Text unter die Uhr.
- Neue Bildschirme am SE und mit `xxxLarge` ansehen.
- WENN Text in einer Zeile über der Karte steht, DANN kein `.fixedSize()` in der Breite: Er macht sonst die ganze Karten-Oberfläche breiter als den Schirm. Stattdessen `minimumScaleFactor`.

## Karten und Ecken
- `GameRadius`: `bar` 6 (Balken), `small` 12 (kleine Knöpfe, Felder, Bilder), `medium` 16 (Listenzeilen, große Knöpfe), `large` 24 (Fenster, große Karten).
- `.gamePanel()` = Glas-Karte auf dunklem Grund, `.gameOverlayCard()` = Fenster über der Karte. Keine weißen Karten.

## Achtung
UI-Tests suchen Knöpfe nach großgeschriebenem Text (`SPEICHERN`, `WEITER`, `SENDEN`), siehe [Test-Setup](../stolperfallen/test-setup.md).
