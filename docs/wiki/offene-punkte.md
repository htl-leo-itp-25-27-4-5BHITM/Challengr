---
titel: Offene Punkte
stand: 2026-12-29 15:54
code: []
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), docs/projekt/CHRONIK.md (Archiv alter Status-Notizen)]
---

# Offene Punkte (in dieser Reihenfolge)

Erledigtes hier löschen und als Eintrag ins [Log](log.md) schreiben.

## Android
1. Basti testet am echten Handy: Login, iPhone gegen Android, Sensor-Challenges (Kompass-Richtung, Schüttel-Punkte im Vergleich zum iPhone), Töne, Schrei-Challenge mit echtem Ton, QR-Code gegenseitig scannen, Revanche und „Ergebnis teilen“.
   **Backend deployen** (nach Rückfrage, keine Datenbank-Änderung): Die Liga lost keine Kompass-Challenge mehr aus, wenn ein Handy keinen Sensor meldet (`AppClients.someoneLacks`), und gleichzeitige Buchungen überschreiben sich nicht mehr, und nach einem App-Neustart steht die eigene Quiz-Antwort wieder da (braucht auf dem iPhone auch einen neuen Build). Danach fehlen auf Android noch Push (braucht `google-services.json`), Kopfgeld-Bonus im Ergebnis und Chaos-Anzeige (beides am Server gerade pausiert). Details: `docs/projekt/Android-Stand.md`.
2. Google Play (Basti): Identität bestätigen, Händlerstatus (Händler) mit GISA-Auszug als Namensnachweis, Website per Search Console bestätigen, danach Telefonnummern.
3. Schrei-Challenge: iPhone und Android nebeneinander legen, gleich laut sein, Werte vergleichen (Basti). Erst wenn sie ähnlich sind, für die Liga freigeben (`AppClients.NOT_ON_ANDROID`).
4. Datenschutz: Mikrofon-Pegel und Google-QR-Scanner nennen; Android (und ggf. Firebase/Google) ergänzen, wenn die Android-Version erscheint; `pruefen.mjs` meldet „Datenschutz-Seite erwähnt Android“. Basti liest die geänderte Push-Passage gegen.

## Schutz (Etappe B aus dem Review)
- Etappe A mit der echten App prüfen (Basti): Fremden in der Nähe herausfordern, ablehnen, erneut herausfordern → „Dieser Spieler ist nicht erreichbar“.
- **[Sichtbarkeit wählen](systeme/karte.md):** live und in Build `2612231920`.
- Etappe B, Punkt 8 ([Messwerte, `X-App-Features`](systeme/real-life-challenges.md#gespeicherte-messwerte), [Rückkehr](komponenten/dashboard.md)): Server und Dashboard sind live.
  Der Header ist in Build `2612231920`. Speichern und Rückkehr-Karte sind lokal geprüft ([Log](log.md)). Live noch nicht bestätigt: Seit dem Deploy am 23.12. gab es kein Battle (Stand 19:58).
  Sobald zwei echte Konten eine Challenge mit Messung gespielt haben (z. B. Reaktions-Test, nicht gegen den Bot), müssen in `battle_metric` zwei Zeilen stehen (Claude, nur lesen).
- App-Store-Datenschutzangaben: prüfen, ob gespeicherte Messwerte (Liegestütze, Meter) als „Fitness“ anzugeben sind; `PrivacyInfo.xcprivacy` nennt bisher nur „Gameplay Content“.

## App
- **Revanche und Ergebnis teilen** ([Regeln](systeme/battle-ablauf.md#revanche-seit-2712-android-seit-2912)): mit dem nächsten Build auf zwei echten iPhones prüfen, auch „Bild sichern“.
- **Build `2612231920`:** Sichtbarkeit und Tageslimit von Hand prüfen (Basti hat den Test bestätigt, im lokalen Test-Backend war dazu nichts gespeichert), dann Tester-Text in App Store Connect eintragen und der Gruppe „Schule“ zuweisen (Basti). Er enthält auch die Karte mit weniger Pop-ups aus `2612101340`.
- Uploads brauchen ab April 2027 das iOS-27-SDK (Xcode 27), Warnung von App Store Connect beim Upload.
- Das gelbe Karten-Banner oben verdeckt kurz den Trophäen-Chip.
- Beim Bann zeigt die App keine eigene Meldung (nur Fehler).

## Dashboard
- **Menü am Handy und Datenmodell deployen** (nach Rückfrage, nur Dashboard, keine Datenbank-Änderung).
- Design-Reste: Figuren im Kopf sind am Rand gerade abgeschnitten.

## Erledigt der Nutzer (Claude kann oder darf es nicht)
1. **Push am echten iPhone prüfen** (seit `2611060850` im Build): Mitteilungen erlauben, App *ganz schließen*, sich von einem Freund herausfordern/beschenken lassen →
   kommt die Mitteilung, öffnet ein Tipp das Richtige? Danach kann Claude prüfen, ob sich das Gerät angemeldet hat (`select count(*) from push_token;` > 0).
2. **App-Review-Notiz in App Store Connect** (B5), falls noch nicht geschehen: „Tap the coin button at the bottom → dumbbell icon (Üben) to play a full battle against a bot – no second player needed.“
3. **Schlüssel-Fragmente beim Live-Check (02.12.):** Beim Auflisten der Umgebungsvariablen im Backend-Pod sind Bruchstücke von `APNS_PRIVATE_KEY` bzw. `ASC_PRIVATE_KEY`
   in die Ausgabe des Agenten geraten (nur lokal, keine vollständigen Schlüssel). Entscheiden, ob beide Schlüssel neu erstellt werden (Apple Developer → Keys, dann Secrets `challengr-apns` bzw. `challengr-asc` neu setzen).
4. **Bitwarden:** `zsh ~/Developer/ChallengrProjekt/bitwarden_import.sh` ausführen → baut eine Import-Datei aus Kubernetes-Secrets, Schlüsselbund und APNs-.p8;
   in Bitwarden unter Einstellungen → Tresor → „Einträge importieren“ (Format „Bitwarden (json)“) einlesen, im Terminal Enter → Datei wird gelöscht.
   Danach `~/Downloads/AuthKey_Q2JV5PL6S8.p8` löschen, `AuthKey_5837P8K647.p8` (falls noch da) ebenfalls in Bitwarden, Claude Bescheid geben
   (dann „Wo die Passwörter liegen“ in [Deployment](komponenten/deployment.md) auf Bitwarden umstellen, Skript löschen).
5. **Dashboard-Feedback abhaken:** erledigt sind „Overlay verbessern/schöner“ (2×), „Alle Emojis“ (→ 48), „Länderkompass hängt bei 3“, „Name schwer zu finden“,
   „Gegner-Antwort sehen“, „Spieler ineinander“, „keine Markierung bei Dailys“, „Beta-Skin“ und die 9 Einträge vom 13.–19.10.
   Die Meldung von `mskes07` zu `bin_der_dominik` (per Hand auf 1342 Trophäen gesetzt) auf „Erledigt“, nicht sperren.
6. **Nächtliches Backup bestätigen:** im Dashboard unter System → Backups nachsehen, ob täglich eins dazukommt.
7. **Dashboard-Zugang:** 2FA bei `test` löschen oder besser eigene Konten mit Rolle `admin`.
8. **Instagram `challengr.game` prüfen**, falls noch nicht geschehen: Am 14.10. kamen Mails „New login … Samsung SM-A556B/SM-A566B“ und „password has been changed“. War das nicht das Team: Passwort ändern, 2FA an.

## Vor dem Test an der ganzen Schule
Testplan: erst die 5. Klassen für 1–2 Wochen (Link nur in deren Klassen-Chats, Tester-Limit z. B. 150), dann die ganze Schule mit Plakat und Mail an den Professor.
- **Mailserver in Keycloak** (Realm **challengr** → Realm settings → Email; z. B. Gmail mit App-Passwort, `smtp.gmail.com:587`, StartTLS; *Save*, dann *Test connection*).
  Danach „Verify email“ wieder an. Ohne Mailserver geht „Passwort vergessen“ nicht – solche Fälle im Keycloak-Admin manuell zurücksetzen.
  Keycloak 24 kann keine Login-Codes per Mail – wer „einen Code“ verlangt bekommt, hat 2FA am Konto. Danach möglich: Mail ans Team bei neuer Meldung (Backend bräuchte dasselbe App-Passwort als Secret).
- **Keycloak auf `start` statt `start-dev`** (`k8s/` Keycloak-Deployment; braucht Hostname-/Proxy-Einstellungen, vorher Backup).
- **Moderation/Sicherheit:** eigene Admin-Konten, pflegbarer Namensfilter – Basti hat noch nicht entschieden.

## Braucht eine Entscheidung
- **Nächste Figur** (auch Feedback-Wunsch „mehr weibliche Figuren“): Entwürfe **Kira** (Kunoichi), **Riot** (Rockerin), **Valka** (Walküre) und Frost in
  `Character3D/entwuerfe_spielerinnen/` (Code `Character3D/pipeline/char/preview/entwuerfe.js`, rendern aus `char/`: `node preview/entwuerfe.mjs <ordner>`;
  ältere Vorlagen Vex/Blaze/Nova/Raven in `maedels.js`) – umsetzen mit dem Agenten `figuren-pipeline`, z. B. als Belohnung des nächsten Events.
- Aus dem Feedback: Trophäen für Events (Vorschlag: nein, verzerrt die Liga – lieber Sticker/Coins), Musik pro Challenge, eigene Quizfragen einreichen
  (mit Freigabe im Dashboard), eigene Hotspots (mit Freigabe), Sounds für alle Knöpfe, Trophy Road: Belohnungen antippen; „Spiele anklicken“ unklar – nachfragen.
- Seit dem Ende des Beta-Events (30.11.) ist der Event-Tab leer bis zum nächsten Event (`QuestCatalog.EVENTS`). Figuren-Emotes und die nächsten Events sind bewusst noch nicht geplant.

## Nächste Feature-Ideen (Vorschlag in dieser Reihenfolge)
Klassen-Duell (Rangliste der Klassen pro Woche) → Saisons (Trophäen alle 6–8 Wochen zurück, Saison-Belohnung).
Kleiner: Sticker tauschen, Hotspot-König, mehr Hotspots, Streak-Belohnung (7 Tage → seltener Sticker), weitere Skins (Rahmen steht: `GameCharacter.skinOf`/`skins`, `CharacterCatalog`),
Shop-Items mit Wirkung (50:50-Joker, Revanche-Ticket, Trophäen-Schild, Tarnumhang), dann Shop öffnen.
Zum Zeitplan (Englisch → Android → Release): `docs/projekt/Plan-bis-Jaenner.md`.

## Laufender Betrieb
Meldungen im Dashboard regelmäßig ansehen. TestFlight-Feedback: Dashboard → Feedback → „Markdown (ZIP)“ → Agent `feedback-sichter` → im Dashboard abhaken.
Crashs in App Store Connect prüfen. TestFlight-Builds laufen nach 90 Tagen ab.

## Später (App Store)
Eigener Server + Domain, EU-Händlerstatus in App Store Connect, WebApp mit Login.
