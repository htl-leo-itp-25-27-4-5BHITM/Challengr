---
titel: Real-Life-Challenges – was das iPhone misst
stand: 2026-12-29 20:32
code:
  - Swift/Challengr/Challengr/Logic/BattleScreen.swift
  - Swift/Challengr/Challengr/Logic/ChallengeSeed.swift
  - Backend/challengrbackend/src/main/java/boundary/MetricResults.java
  - Backend/challengrbackend/src/main/java/control/ChallengeRepository.java
  - Backend/challengrbackend/src/main/java/control/RealLifeChallengeSync.java
  - Backend/challengrbackend/src/main/java/control/AppClients.java
  - Backend/challengrbackend/src/main/java/control/BattleMetricStore.java
  - Swift/Challengr/Challengr/Logic/AppFeatures.swift
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/logic/SensorRules.kt
  - Backend/challengrbackend/src/main/resources/reference-data.sql
quellen: [Code (Explore-Abgleich 14.12.)]
---

# Real-Life-Challenges

Liga Real-Life (`RANKED_REALLIFE`) lost eine Challenge aus der Kategorie „iPhone“ aus; beide messen am eigenen Handy, der Server vergleicht.
Ablauf, 45-s-Frist und schlechtester Wert bei fehlendem Ergebnis: [Battle-Ablauf](battle-ablauf.md).

## Challenges
| Challenge (Text) | Dauer | Messwert | Besser |
|---|---|---|---|
| Sprint-Challenge (nur Friendly) | 5 s Countdown der Erklärung, 15 s Sprint | größte Luftlinie vom ersten Standort nach „LOS!“ in m (GPS der Karte) | mehr |
| Check-In-Spot (**auf dem Server abgeschaltet**) | ohne Timer | Ziel zufällig bis 500 m um den Herausforderer, Treffer ≤ 30 m | wer zuerst eincheckt |
| Kompass-Präzision | 10 s mit Anzeige, 10 s blind drehen | Abweichung zum Zielwinkel 0–180° | weniger |
| Shake-Challenge | 3 s Countdown der Erklärung, 10 s | Summe der Beschleunigung über 0,2 g | mehr |
| Liegestütz-Zähler | 30 s | Wiederholungen per Face-Tracking (unter 0,25 m / über 0,35 m) | mehr, Gleichstand = Konflikt |
| Schrei-Challenge | 5 s Countdown der Erklärung mit Gehör-Warnung, 10 s | lautester Durchschnittspegel in dB; die App zeigt ihn als 0–100 (−60 dB = 0, 0 dB = 100) | mehr |
| Foto-Beweis (Kamera-Farbe) | – | Farbähnlichkeit 0–1 | mehr; **auf dem Server abgeschaltet** |
| Länder-Kompass | 15 s | Abweichung zur Richtung der Hauptstadt (28 Länder) | weniger |
| Reaktions-Test | 3 Runden, Warten 1,5–4 s | Durchschnitt in ms (zu früh / nicht getippt = 1000 ms) | weniger |
| Zeitgefühl | Zielzeit 5–10 s | Abweichung zur Zielzeit in ms | weniger |

## Regeln
- WENN eine Challenge startet, DANN wählt die App die Ansicht **am Text** (`BattleScreen.forChallenge`): Kategorie „Wissen“ → Wissen, andere Kategorie außer „iPhone“
  → normales Battle („Geschafft“); bei „iPhone“ Schlüsselwörter wie „Sprint-Challenge“, „Check-In-Spot“, „kompass“, „schüttel“, „liegest“. Texte deshalb nie umformulieren.
- WENN beide Spieler dieselbe Challenge spielen, DANN hängen Zielwinkel, Land, Wartezeiten und Zielzeit an der Battle-Nummer (`ChallengeSeed`), beide bekommen dasselbe.
- WENN der Herausforderer keinen bekannten Standort hat, DANN bekommt der Check-In-Spot kein Ziel; die App zeigt „Der Zielpunkt konnte nicht geladen werden.“
  und bietet nur Aufgeben an (kein normales Battle).
- WENN ein Spieler auf Android ist, DANN werden Schrei-Challenge, Liegestütz und Foto-Beweis nicht ausgelost (`AppClients.NOT_ON_ANDROID`). Die Schrei-Challenge geht dort seit 29.12. im Friendly; für die Liga müssen erst die Mikrofone von iPhone und Android nebeneinander verglichen werden.
- WENN die Chaos-Stunde „Nur Schreien“ läuft, DANN nur die Schrei-Challenge ([Chaos-Stunde](chaos-stunde.md)).

- WENN die 30 s der Liegestütze um sind, DANN schickt die App das Ergebnis selbst (früher erst nach „Ergebnis senden“).
- WENN Reaktions-Test oder Zeitgefühl fertig sind, DANN sieht man 2,5 bzw. 3 s den eigenen Wert, dann wird gesendet und auf den Gegner gewartet.

## Kategorien
5 Kategorien in `reference-data.sql` (Z. 6–10): **Fitness**, **Wissen**, **Mutprobe**, **iPhone** (diese Seite), **Customer** (von der Community).
Fitness und Mutprobe sind normale Battles ohne Messung (nur im Friendly, beide tippen „Geschafft“; Mutproben seit 23.12. nur unter Freunden), Wissen läuft in der Liga als [Quiz-Show](quiz-show.md).
Neue Challenges legt das [Dashboard](../komponenten/dashboard.md) an. Länder-Kompass, Reaktions-Test und Zeitgefühl stehen nicht in `reference-data.sql`,
`RealLifeChallengeSync` legt sie beim Start an.

## Sonderfälle
- **Plausibilität:** Der Server begrenzt alle Werte: Kompass/Länder 0–180°, Reaktion 100–5000 ms, Timing 0–60 000 ms, Sprint 0–150 m,
  Lautstärke −60–0 dB, Schütteln 0–8000, Liegestütze 0–60, Kamera 0–1; NaN zählt als schlechtester Wert. Der Wert muss zur gespielten Challenge passen.
  Der Check-in wird nicht nachgeprüft.
  Einzige Sperre: Liegestütze zählen nicht, wenn das Handy kippt oder sich bewegt.
- **Frage nach Mikrofon oder Kamera:** kommt bei der Erklärung, bis zur Antwort steht die Uhr (Android und seit 29.12. iPhone).
- **Verweigerte Berechtigung** (Standort, Mikrofon, Kamera): keine eigene Meldung, die Challenge läuft weiter und schickt den schlechtesten Wert
  (Sprint 0 m, Lautstärke −60 dB, Kamera 0; Check-in nie erreicht). Der Rest der App läuft normal. Ohne TrueDepth-Kamera: Hinweis „kein Face-Tracking“.
- Shake-Text in der Datenbank sagt „5 Sekunden“, gemessen werden 10 s.
- Abgeschaltet über `ChallengeRepository.DISABLED_PREFIXES` (weder Liga noch Friendly, Ablehnung „Diese Challenge ist gerade nicht verfügbar“):
  Foto-Beweis, seit 23.12. auch Check-In-Spot und die Mutproben „High-Five mit fremder Person“ und „peinliche Story“ (Schutz Minderjähriger).
- Sprint gibt es seit 23.12. nur noch im Friendly (`FRIENDLY_ONLY_PREFIXES`), nicht in der Liga und nicht beim Üben.
- Foto-Beweis: Farbvergleich noch nicht zuverlässig; die Zielfarbe würde pro Gerät verschieden gezogen.
- **Android misst gleich, mit diesen Unterschieden:** Schüttel-Punkte zählen nach vergangener Zeit statt nach Zahl der Messungen (Sensoren sind verschieden schnell).
  Beim Sprint zählen Standorte ungenauer als 50 m nicht. Liefert der Kompass nichts, zählen 180°.
  Bei der Schrei-Challenge zählen die ersten 0,6 s nicht (eigener Startton), Musik und Töne der App schweigen so lange.

## Gespeicherte Messwerte
Tabelle `battle_metric`: Battle, Spieler, Art (`MetricResults.Kind.key`), Wert, Zeitpunkt. Grundlage für Obergrenzen, Betrugserkennung und Rekorde, die App zeigt sie nicht an.
- Gespeichert wird der gewertete Wert, also nach den Grenzen aus `clamp`. Ein Wert genau auf der Grenze heißt: Es kam mehr an.
- WENN ein Spieler nichts schickt, DANN gibt es keine Zeile (nicht der schlechteste Wert). Übungs-Battles werden nicht gespeichert.
- WENN das Speichern scheitert, DANN läuft das Battle trotzdem weiter (nur eine Warnung im Log).
- WENN ein Konto gelöscht wird, DANN auch seine Messwerte; die des Gegners bleiben.

## Was eine App kann (`X-App-Features`)
- Beide Apps schicken mit jeder REST-Anfrage eine Liste, z. B. `quiz,sprint,reaction`. Sie steht in `AppFeatures.swift` und `AppFeatures.kt`. Android lässt `compass` und `country` weg, wenn der Kompass-Sensor fehlt.
- **Neue Challenge oder neuer Modus:** Namen in der App ergänzen und am Server mit `AppClients.allSupport("name", a, b)` prüfen. Unbekannt oder kein Header = kann es nicht.
  Der Übungs-Bot hat keine App, ihn nicht mitgeben. Namen nie umbenennen, alte Builds schicken sie weiter.
- **Liga-Auslosung (live seit 29.12.):** WENN eine App eine Liste schickt und der Messwert der Challenge darin fehlt, DANN wird sie nicht ausgelost (`AppClients.someoneLacks`). Ohne Liste gilt „kann es“. Im Friendly prüft der Server das nicht. `NOT_ON_ANDROID` gilt zusätzlich. Die Liste liegt nur im Speicher und kommt nach einem Neustart mit der nächsten Anfrage wieder.

## Wo im Code
- App: `Logic/BattleScreen.swift` (Erkennung Z. 25–42), `Logic/ChallengeSeed.swift`, `Views/MapView.swift` (Ansicht wählen 606–704),
  `Views/SprintChallengeView.swift`, `CheckInSpotView.swift`, `CompassChallengeView.swift`, `ShakeChallengeView.swift`, `PushupChallengeView.swift`,
  `LoudnessChallengeView.swift`, `CameraChallengeView.swift`, `CountryCompassView.swift`, `ReactionChallengeView.swift`, `TimingChallengeView.swift`,
  `Services/MotionManager.swift`, `Services/SoundMeter.swift`
- Backend: `boundary/MetricResults.java` (besser/schlechter, Grenzen 46–55), `boundary/BattleService.java` (Check-in-Ziel 166–189, Auslosung 392–413),
  `control/ChallengeRepository.java`, `control/RealLifeChallengeSync.java`, `control/AppClients.java`, `resources/reference-data.sql`

## Hängt zusammen mit
[Battle-Ablauf](battle-ablauf.md), [Liga und Trophäen](liga-trophaeen.md), [Chaos-Stunde](chaos-stunde.md), [Android](../komponenten/android.md)
