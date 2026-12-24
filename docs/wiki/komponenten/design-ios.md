---
titel: Design-Regeln der iPhone-App
stand: 2026-12-24 02:40
code:
  - Swift/Challengr/Challengr/Views/GameTypography.swift
  - Swift/Challengr/Challengr/Views/GameButtonStyle.swift
  - Swift/Challengr/Challengr/Views/GamePrimaryButton.swift
  - Swift/Challengr/Challengr/Views/GameStyle.swift
  - Swift/Challengr/Challengr/Views/GameHeader.swift
  - Swift/Challengr/Challengr/Views/MapMainMenu.swift
quellen: [Sichtprüfungen vom 23. und 24.12. in TestHarness/shots_design_knoepfe/BERICHT.md und TestHarness/shots_design_schrift/BERICHT.md (außerhalb des Repos)]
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
  Benutzt in Shop, Aufgaben, Sticker, Figur, Trophy Road, Rangliste. Ausnahme: Das Profil hat seine zwei Reiter als Kopfzeile.
- Menü an der Münze (`MapMainMenu`): Symbol und Name. WENN ein Eintrag dazukommt oder ein Name länger wird, DANN am SE und auf Englisch prüfen, ob sich die Namen im Bogen berühren.

## Schrift
- `.gameFont(.stufe, .gewicht)`, immer die runde Schrift. Stufen (`GameTextSize`): `caption` 11, `small` 13, `body` 15, `headline` 17, `title` 20,
  `screenTitle` 24, `hero` 28, `display` 34. **Nichts unter 11 pt.** Einzelne Riesenzahlen (Countdown, Ergebnis ab 40 pt) bleiben fest.
- Wächst mit „Größerer Text“ mit, höchstens bis `xxxLarge` (`gameTypeLimit()` in `ChallengrApp.swift`).
- `.font(.game(…))` ist fest: nur für Karten-Pins und Symbole in festen Kreisen.
- Nebentext: `GameStyle.secondaryText` (Weiß mit 75 %), nicht blasser.
- WENN Text wachsen kann, DANN `minHeight` statt `height`.
- Kacheln (`GameStatTile`), Liga-Karte im Profil und Battle-Leiste wachsen nur bis `xLarge`: Dort stehen mehrere Teile nebeneinander, mehr hat keinen Platz.

## Kleines iPhone und große Schrift
- Aktionsknopf fest unten: Inhalt in eine `ScrollView`, der Knopf per `safeAreaInset(edge: .bottom)` mit deckendem Hintergrund. So liegt er nie unter dem Rand oder über Text.
- `GameScreen.isSmall` (Höhe unter 700 pt, z. B. iPhone SE): Vorschauen, Bühnen und Listen kürzer halten.
- WENN etwas beim Spielen sichtbar sein muss (Zähler, Zeit), DANN muss es ohne Scrollen passen, auch am SE mit größter Schrift (Beispiel: `counterSize` in `PushupChallengeView`).
- WENN eine `ScrollView` ohne Kopfzeile bis oben reicht, DANN `.clipped()`, sonst läuft der Text unter die Uhr.
- Neue Bildschirme am SE und mit `xxxLarge` ansehen.

## Karten und Ecken
- `GameRadius`: `bar` 6 (Balken), `small` 12 (kleine Knöpfe, Felder, Bilder), `medium` 16 (Listenzeilen, große Knöpfe), `large` 24 (Fenster, große Karten).
- `.gamePanel()` = Glas-Karte auf dunklem Grund, `.gameOverlayCard()` = Fenster über der Karte. Keine weißen Karten.

## Achtung
UI-Tests suchen Knöpfe nach großgeschriebenem Text (`SPEICHERN`, `WEITER`, `SENDEN`), siehe [Test-Setup](../stolperfallen/test-setup.md).
