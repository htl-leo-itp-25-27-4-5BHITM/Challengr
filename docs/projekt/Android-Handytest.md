# Android am echten Handy testen

Dauer etwa 30 Minuten. Du brauchst das Android-Handy mit Kabel, dein iPhone mit der TestFlight-App und zwei Konten, die befreundet sind.
Notiere bei einem Fehler: Schritt, was du erwartet hast, was passiert ist, Uhrzeit (damit Claude die Server-Protokolle findet).

## Installieren
1. Am Handy: Einstellungen → Über das Telefon → siebenmal auf „Build-Nummer“ tippen, dann in den Entwickleroptionen „USB-Debugging“ einschalten.
2. Handy anstecken, die Frage am Handy erlauben. Dann im Terminal:
   ```
   cd ~/Developer/ChallengrProjekt/Challengr-android/Android/Challengr
   ~/Library/Android/sdk/platform-tools/adb devices
   ./gradlew :app:assembleDebug
   ~/Library/Android/sdk/platform-tools/adb -d install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   `-d` nimmt das Handy am Kabel, auch wenn ein Emulator läuft.

## 1. Anmelden
- [ ] Anmelden mit dem echten Konto, danach Onboarding, Sichtbarkeit und Standort-Frage → Karte mit deiner Figur am richtigen Ort
- [ ] App ganz schließen und öffnen → ohne neues Anmelden wieder auf der Karte
- [ ] Flugmodus an, App neu öffnen → „Keine Verbindung …“, Flugmodus aus → Karte kommt von selbst

## 2. Mitteilungen
- [ ] Mitteilungen erlauben, App ganz schließen. Vom iPhone herausfordern → Mitteilung kommt, Tipp öffnet die Anfrage (sie gilt nur 60 Sekunden)
- [ ] App schließen, vom iPhone ein Geschenk schicken → Mitteilung kommt, Tipp öffnet „Freunde“
- [ ] Einstellungen → Mitteilungen aus → es kommt nichts mehr; wieder ein → es kommt wieder

## 3. iPhone gegen Android
- [ ] Beide sehen sich auf der Karte, Figur und Rang stimmen
- [ ] Friendly: Reaktions-Test, Schütteln, Kompass (zeigt der Pfeil am Handy wirklich in die Richtung?)
- [ ] Liga Quiz-Show: gleiche Fragen, gleicher Punktestand auf beiden
- [ ] Schrei-Challenge: Handys nebeneinander, gleichzeitig gleich laut sein, dreimal. Werte aufschreiben → danach entscheiden wir, ob sie in die Liga darf
- [ ] Mitten im Battle am Android-Handy kurz Flugmodus an und wieder aus → Battle geht weiter oder das Ergebnis kommt nach
- [ ] „Revanche“ und „Teilen“ im Ergebnis

## 4. Gefühl
- [ ] Vibration und Töne kommen, sind nicht zu laut; laufende Musik läuft weiter
- [ ] Karte ruckelt nicht, Handy wird nach 10 Minuten nicht heiß
- [ ] QR-Code: iPhone scannt Android und umgekehrt

## 5. Zum Schluss
- [ ] Mit einem **Wegwerf-Konto**: Einstellungen → Konto löschen → danach ist kein Anmelden mit diesem Konto mehr möglich
