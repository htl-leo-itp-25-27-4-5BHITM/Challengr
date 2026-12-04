# Plan bis Ende Jänner 2027 (Stand 04.12.2026)

**Ziel:** Challengr auf Deutsch und Englisch, dazu eine Android-Version, und dann der öffentliche Start
in App Store und Play Store. Reihenfolge: Englisch → Server-Vorarbeit → Android → Release.

## Ehrliche Einschätzung

- **iOS-Start Ende Jänner ist machbar.** Er hängt weniger am Code als an Punkten, die Basti klären muss:
  Schule und Leo Cloud, EU-Händlerstatus, Keycloak im Produktionsmodus, Mailserver.
- **Android Ende Jänner ist knapp.** Ein neues privates Play-Konto braucht zuerst einen geschlossenen Test mit
  mindestens 12 Testern über 14 Tage. Danach prüft Google den Antrag auf Produktion, das dauert noch einige Tage.
  Android muss also **bis etwa 10. Jänner testbar** sein. Realistisch ist ein Android-Test im Jänner und der
  öffentliche Android-Start Anfang Februar.
- **Nicht alles auf einmal.** Android startet mit dem Kern, der Rest kommt mit Updates. Jedes Feature auf zwei
  Plattformen heißt doppelt testen, und Updates nach dem Start geben einen Grund, die App wieder zu öffnen.

## Sofort anstoßen (kein Code, dauert Tage bis Wochen)

1. **Google-Play-Entwicklerkonto** anlegen: 25 $ einmalig, die Identitätsprüfung dauert ein paar Tage.
2. **Mindestens 12 Android-Tester** sammeln (Klasse, Freunde). Jeder braucht ein Google-Konto.
3. **Mit der Schule klären,** ob die öffentliche App auf der Leo Cloud laufen darf. Wenn nicht: VPS und Domain
   (Checkliste Teil C in `docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md`).
4. **EU-Händlerstatus** in App Store Connect angeben. Als Privatperson ohne Einnahmen geht das als „Nicht-Händler“.
5. **iOS-Build ohne Riss-Wächter** hochladen. Der aktuelle Build läuft um den 13.02. ab.

## Reihenfolge

| Zeitraum | Was | Wer |
|---|---|---|
| bis 07.12. | Build ohne Riss-Wächter, Play-Konto, Tester sammeln, Frage an die Schule | Basti |
| 08.–14.12. | **Englisch:** App-Texte (`Localizable.xcstrings`), Server (Challenge per ID statt deutschem Text, `?lang=en`, Push als `loc-key`), englische Quiz-Fragen, Datenschutz-Seite auf Englisch und mit Android | Claude |
| 15.–21.12. | **Server-Vorarbeit Android:** Header `X-App-Platform`/`X-App-Version`, Push über Firebase (FCM), Web-Seite „Konto löschen“ (Pflicht bei Google), Keycloak-Client `challengr-android`. Danach Android-Projekt mit Login und Karte | Claude; Keycloak-Client legt Basti an |
| 22.12.–06.01. (Ferien) | **Android-Kern:** Spieler in der Nähe, Herausfordern, Liga, Friendly, Quiz-Show, faire Challenges, Freunde, Profil, Push | Claude; Basti testet auf dem eigenen Handy |
| 07.–13.01. | Geschlossener Play-Test startet (14 Tage). iOS-Start vorbereiten: Keycloak mit `start`, Mailserver, Store-Texte DE/EN, Screenshots, Altersfreigabe, Review-Notiz, Shop-Platzhalter weg | beide |
| 14.–20.01. | Test an der Schule mit beiden Plattformen (erst die 5. Klassen), Moderation | Basti |
| 21.–27.01. | Fehler aus dem Test beheben, wenn nötig Umzug auf den VPS, iOS zur Prüfung einreichen | beide |
| 28.–31.01. | **iOS live.** Play: Antrag auf Produktion nach dem 14-Tage-Test | Basti |
| Anfang Februar | **Android live** | |

Für Android gilt `docs/projekt/Android-Roadmap.md` (Technik, Fairness, Server-Vorarbeit). `Android-Fable-Plan.md`
ist veraltet. Aufträge an Fable nur mit Ziel, Fakten und Grenzen, ohne Tagesplan.

## Was zum Start drin ist und was draußen bleibt

**Drin, auf beiden Plattformen:** Liga mit Trophäen und Rängen, Friendly, Quiz-Show (Fragen auf Deutsch und
Englisch), Übung, Freunde, Rangliste, Profil, Figuren mit Stufen, Tagesaufgaben und Check-ins, Melden, Blockieren,
Bann, Unsichtbar, Push.

**iOS bleibt wie jetzt** (ohne Riss-Wächter), inklusive Sticker, Kopfgeld, Erzfeind, Chaos-Stunde und 3D-Figuren.

**Android zum Start ohne** 3D-Figuren (erst Bilder), Liegestütze (ARKit gegen ML Kit, viel Aufwand) und
Kamera-Challenge. Sticker, Kopfgeld, Erzfeind und Chaos-Stunde kommen auf Android, sobald der Kern läuft.

**Zwischen den Plattformen nur faire Challenges.** Die Schrei-Challenge nur iOS gegen iOS oder nur im Friendly,
weil Mikrofone unterschiedlich laut messen.

**Bis nach dem Start draußen:**
- Shop-Items mit Wirkung. Nur das Sticker-Paket bleibt. Die „BALD“-Platzhalter müssen vor dem App-Store-Start weg,
  sonst lehnt Apple ab.
- Riss-Wächter.
- Echtgeld (kein StoreKit, keine Google-Play-Abrechnung).

## Kosten

**Android:**

| Posten | Kosten |
|---|---|
| Google-Play-Entwicklerkonto | 25 $ einmalig (ca. 24 €) |
| Android Studio, Kotlin, MapLibre, OpenFreeMap-Kacheln, Firebase Cloud Messaging, ML Kit | kostenlos |
| Testgerät | eigenes Android-Handy; optional ein zweites günstiges Gerät eines anderen Herstellers (ca. 100–150 €) |

**Sonst:**

| Posten | Kosten |
|---|---|
| Apple Developer | 99 €/Jahr (läuft bis 13.10.2027) |
| VPS und Domain | ca. 5–10 €/Monat plus ca. 10–20 €/Jahr, nur wenn die Leo Cloud für den Start nicht erlaubt ist |
| Mailserver für „Passwort vergessen“ | kostenlos über SMTP eines bestehenden Mailkontos möglich |

Die Beträge für VPS, Domain und Gerät sind Schätzungen. Vor dem Kauf aktuelle Preise prüfen.

## Offene Entscheidungen

- **Shop:** Was die Items bewirken sollen, wird gerade per ChatGPT gebrainstormt. Danach wählt Basti aus.
  Zum Start bleibt es beim Sticker-Paket.
- **Serie (`streak`):** Heute zeigt sie 0, solange man an diesem Tag noch nicht gespielt hat. Soll sie bis zum
  Tagesende von gestern weiterzählen? Das ist eine Regel, darum hat Basti zu entscheiden.
- **Roadmap im Dashboard** (`roadmap-start.json`): Dort steht Android als „2027, SOLL“ und der App Store als
  „2027“. Mit diesem Plan rückt beides vor, die Roadmap muss nachgezogen werden.
