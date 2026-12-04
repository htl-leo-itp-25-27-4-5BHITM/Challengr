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
   Vorher klären, ob es als **Organisation** über das Gewerbe geht. Laut mehreren Quellen (nicht direkt bei Google
   bestätigt) gilt der 14-Tage-Test mit 12 Testern nur für private Konten. Eine Organisation braucht dafür eine
   D-U-N-S-Nummer: gratis, dauert aber bis zu 30 Tage. Ob ein Einzelunternehmen als Organisation durchgeht, ist noch offen.
2. **Mindestens 12 Android-Tester** sammeln (Klasse, Freunde). Jeder braucht ein Google-Konto.
3. **Server:** Challengr soll Geld verdienen. Eine App mit Einnahmen auf der Leo Cloud der Schule ist deshalb
   wahrscheinlich nicht erlaubt. VPS und Domain einplanen (Checkliste Teil C in
   `docs/audit/TESTFLIGHT_SECURITY_CHECKLIST.md`) und die Schule fragen, ob die App bis zum Umzug auf der Leo Cloud
   bleiben darf.
4. **EU-Händlerstatus** in App Store Connect als **Händler** angeben (Gewerbe Arachne Web). Der App Store zeigt dann
   in der EU Adresse, Telefon und E-Mail öffentlich an. Google Play zeigt bei Apps mit Käufen ebenfalls eine Adresse.
5. **iOS-Build ohne Riss-Wächter** hochladen. Der aktuelle Build läuft um den 13.02. ab.
6. **WKO-Gründerservice** (für Mitglieder gratis) fragen:
   - ob der Gewerbewortlaut den Verkauf einer App und von In-App-Käufen abdeckt,
   - Kleinunternehmerregelung (Auszahlungen kommen von Apple und Google aus Irland),
   - Einkommensteuer und SVS.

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
- Echtgeld. Es kommt nach dem Start mit Welle 2 (siehe „Geld verdienen“).

## Shop in Wellen (Vorschlag vom 04.12., Basti entscheidet)

- Der Shop verkauft Komfort und Angeben, nie einen Vorteil in der Liga.
- Was man sich erspielt (Auren über Figurenstufen, Skins wie der Blitzritter, Event-Figuren), wird nicht verkauft,
  sonst verliert es seinen Wert. Unsichtbar bleibt gratis. Außer dem Sticker-Paket gibt es nichts Zufälliges.
- Neue Items kommen nach dem Start in Wellen, nicht alle auf einmal. Jede Welle ist ein Grund, die App wieder zu
  öffnen, und bis dahin sparen die Spieler Coins an.

| Wann | Was | Preis (Richtwert) | Aufwand |
|---|---|---|---|
| Start | Nur das Sticker-Paket (gibt es schon). Die 9 Platzhalter und „öffnet bald“ ausblenden | 100 | klein |
| Welle 1 (ca. Februar) | **Aufgabe tauschen:** eine Tagesaufgabe einmal am Tag gegen eine andere tauschen | ca. 25 | klein |
| | **Profilrahmen** (3 Stück), sichtbar im Profil und in der Rangliste | ca. 300 / 600 / 1000 | mittel (Grafik) |
| Welle 2 (ca. März) | **Finisher:** eigene Siegesanimation, die auch der Gegner sieht (2–3 Stück) | ca. 800–1500 | mittel bis groß |
| | **Echtgeld:** Unterstützer-Paket, danach Kosmetik in €; Abrechnung über StoreKit 2 und Google Play Billing, der Server prüft jeden Kauf | 3–5 € bzw. 0,99–2,99 € | groß |
| später prüfen | 50:50-Joker, nur in der Übung und im Friendly-Quiz (die Liga-Quiz-Show bleibt ohne) | ca. 50 | mittel |

Vor Welle 1 die Coin-Stände in der Live-Datenbank ansehen (nur lesen) und danach die Preise festlegen. Wer seit dem
Start spart, soll nicht am ersten Tag alles kaufen können. Die neuen Items ersetzen die 9 alten in `reference-data.sql`.

## Geld verdienen (entschieden am 04.12.)

Challengr soll über das Gewerbe Arachne Web Geld bringen. Die Einnahmen hängen fast nur an der Zahl aktiver Spieler,
meist zahlen nur 1–3 % davon überhaupt etwas. Deshalb kommt zuerst das Wachstum (mehr Schulen und Orte), dann das Geld.

**Reihenfolge:**
1. **Start:** kein Echtgeld. Ziel sind Spieler und viele Spieler an ein, zwei Orten.
2. **Welle 2:** Als erstes Produkt ein **Unterstützer-Paket** (einmalig ca. 3–5 €: eigener Rahmen und Abzeichen
   „Unterstützer“). Damit wird die Zahlung über Apple und Google samt Prüfung am Server einmal ganz getestet. Danach
   **Kosmetik zum Direktkauf** (ca. 0,99–2,99 €): Rahmen, Finisher, später eigene Kauf-Skins.
3. **Partner-Orte,** sobald an einem Ort genug Spieler sind: Ein lokaler Betrieb (Café, Bäckerei …) wird Check-in-Ort
   oder sponsert ein Event und zahlt dafür einen Monatsbetrag (Vorbild: Pokémon GO mit McDonald's und Starbucks).
   Abgerechnet wird über das Gewerbe. Orte und Events lassen sich schon im Dashboard anlegen. Es fehlt eine
   Kennzeichnung „Partner“ in der App (Werbung muss erkennbar sein). Nur passende Betriebe (kein Alkohol, keine
   Wetten) und nur öffentliche Orte.
4. **Später:** ein **Saisonpass** statt eines Abos (einmalig ca. 3–5 € pro Saison, Gratis- und Bezahl-Spur, nur
   Kosmetik). Eine Saison ist eine Welle. Belohnungen verschwinden nach Saisonende nicht für immer, sondern kommen
   später in den Shop, damit kein Druck entsteht.

**Nicht:**
- **Coins für Echtgeld:** Sonst würden die Sticker-Pakete zu Lootboxen für Echtgeld. Der OGH sieht Lootboxen seit
  12/2025 zwar nicht als Glücksspiel, aber Apple verlangt dann Gewinnchancen, viele Spieler sind minderjährig, und die
  erspielten Coins wären weniger wert.
- **Werbung:** Personalisierte Werbung an Minderjährige ist in der EU stark eingeschränkt, deshalb bringt sie kaum
  etwas, kostet aber Tracking-Abfrage und fremden Code. Wenn überhaupt, dann später freiwillige Videos gegen eine
  kleine Belohnung.
- **Abo:** Es braucht jeden Monat neue Inhalte, und Guthabenkarten verlängern es nicht.

Für alles mit Echtgeld gilt: nie etwas Zufälliges, nie ein Vorteil in der Liga, Preise direkt in €, auf iOS und
Android gleich.

**Gestrichen:**
- `coin`: Coins gegen Coins.
- Revanche-Ticket: Eine Revanche wäre, wenn überhaupt, ein Gratis-Knopf.
- Challenge neu würfeln: in der Liga Pay-to-win.
- Friendly-Ticket: Friendly ist gratis.
- Emote-Paket: Sticker-Emotes gibt es schon.
- Aura und Figuren-Skins für Coins: Die werden erspielt.
- Alles mit „Stealth“ oder „Unsichtbar“.
- `trophy`, `trophy_boost`, `point_shield`, `combo_booster`: Die Namen klingen nach einem Vorteil in der Liga.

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
| VPS und Domain | ca. 5–10 €/Monat plus ca. 10–20 €/Jahr; wegen der Einnahmen wahrscheinlich nötig (siehe oben) |
| Gebühr pro Kauf | 15 % bei Apple (Small Business Program) und Google (bis 1 Mio. $ im Jahr); bei beiden anmelden, sonst 30 % |
| D-U-N-S-Nummer | kostenlos (nur für ein Google-Konto als Organisation) |
| Mailserver für „Passwort vergessen“ | kostenlos über SMTP eines bestehenden Mailkontos möglich |

Die Beträge für VPS, Domain und Gerät sind Schätzungen. Vor dem Kauf aktuelle Preise prüfen.

## Offene Entscheidungen

- **Shop:** Vorschlag siehe „Shop in Wellen“. Basti entscheidet, welche Items in welche Welle kommen.
  Zum Start bleibt es beim Sticker-Paket.
- **Serie (`streak`):** Heute zeigt sie 0, solange man an diesem Tag noch nicht gespielt hat. Soll sie bis zum
  Tagesende von gestern weiterzählen? Das ist eine Regel, darum hat Basti zu entscheiden.
- **Roadmap im Dashboard** (`roadmap-start.json`): Dort steht Android als „2027, SOLL“ und der App Store als
  „2027“. Mit diesem Plan rückt beides vor, die Roadmap muss nachgezogen werden.
