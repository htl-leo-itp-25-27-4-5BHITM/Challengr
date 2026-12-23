---
titel: FSD-Abgleich – wo steht was im Wiki
stand: 2026-12-14
code: []
quellen: [docs/projekt/FSD.md (Stand 28.09.)]
---

# FSD-Abgleich

Das Schul-FSD `docs/projekt/FSD.md` (Englisch, Stand 28.09.) ist die Checkliste fürs Sprint-Review. Es wird nicht umgeschrieben;
diese Seite zeigt je FSD-Punkt die Wiki-Seite, die ihn beschreibt. Das Wiki folgt dem **Code**: wo das FSD veraltet ist, steht unten,
was heute gilt. Neue Wiki-Seiten zu FSD-Themen hier eintragen.

## FSD-Punkt → Wiki-Seite

| FSD | Thema | Wiki-Seite |
|---|---|---|
| §2, FR-01–02 | Login über Keycloak, Spieler-ID = Keycloak-ID | [Backend → Login](komponenten/backend.md#login-keycloak), [Sicherheit](komponenten/sicherheit.md) (A2) |
| FR-03 | Abmelden in den Einstellungen | [iOS](komponenten/ios.md#einstellungen-sounds-benachrichtigungen) |
| FR-04 | Figur wählen im Onboarding, später ändern | [Figuren-Stufen](systeme/figuren-stufen.md), [Sicherheit](komponenten/sicherheit.md) (B3 Onboarding) |
| FR-05, FR-06 | Profil-Inhalt, Badges | [Freunde und Profil](systeme/freunde.md#profil) |
| FR-07, FR-31–33 | Trophy Road, Start-Wert, Gewinn/Verlust, Ränge | [Liga und Trophäen](systeme/liga-trophaeen.md) |
| FR-34 | Konfliktstrafe | [Liga und Trophäen](systeme/liga-trophaeen.md) (Konflikt-Fall), [Battle-Ablauf](systeme/battle-ablauf.md) |
| FR-35 | Tages-Serie | [Aufgaben und Events](systeme/aufgaben-events.md) |
| FR-08–12 | Karte, Radius, Rangfarbe, Positions-Takt, WebSocket + Polling, 300-m-Meldung | [Karte](systeme/karte.md), [Sicherheit](komponenten/sicherheit.md) (A5) |
| FR-13–14 | 5 Kategorien, zufällige Challenge | [Real-Life-Challenges → Kategorien](systeme/real-life-challenges.md#kategorien) |
| FR-15–20 | Anfrage senden/annehmen/ablehnen/abbrechen, 60 s, Reconnect, Ablehnungsgründe | [Battle-Ablauf](systeme/battle-ablauf.md) |
| FR-21–22, FR-26 | Abstimmung, Aufgeben | [Battle-Ablauf](systeme/battle-ablauf.md) |
| FR-23 | Wissens-Battle | [Quiz-Show](systeme/quiz-show.md) |
| FR-24, AC-12 | iPhone-Challenges mit Dauer und Ziel | [Real-Life-Challenges](systeme/real-life-challenges.md) |
| FR-25, FR-27–30 | 45 s auf Messwert, genau einmal auswerten, Ergebnis nur an zwei Spieler, 10 min → ABANDONED | [Battle-Ablauf](systeme/battle-ablauf.md) |
| FR-36–41 | Freunde per QR/AirDrop, Anfragen, Banner, Entfernen, Geschenke | [Freunde](systeme/freunde.md), [Sticker](systeme/sticker.md) (Geschenke) |
| FR-42–44 | Shop | [Sticker](systeme/sticker.md) (Sticker-Paket), [Warum nur Trophäen](entscheidungen/punkte-vs-trophaeen.md), [Offene Punkte](offene-punkte.md) (Items mit Wirkung) |
| FR-45–47 | Sounds, Ausschalter, lokale Benachrichtigungen | [iOS](komponenten/ios.md#einstellungen-sounds-benachrichtigungen) |
| FR-48–52 | Dashboard: Kennzahlen, Spielersuche, Bann, Challenges anlegen, ERD | [Dashboard](komponenten/dashboard.md), [Sicherheit](komponenten/sicherheit.md) (Bann) |
| §6 Zuverlässigkeit | Reconnect mit Warteschlange, Timeouts 60 s / 45 s / 10 min | [iOS](komponenten/ios.md#einstellungen-sounds-benachrichtigungen), [Battle-Ablauf](systeme/battle-ablauf.md) |
| §6 Wartbarkeit, AC-18 | Tests, Deploy bricht bei rotem Test ab | [Befehle](befehle.md) |
| §6 Rahmen | iOS 17.6, Quarkus mit Java 21, Leo Cloud, Keycloak | [iOS](komponenten/ios.md), [Backend](komponenten/backend.md), [Deployment](komponenten/deployment.md) |
| §6 Minderjährige | möglichst wenig persönliche Daten, Standort | [Grundsätze](entscheidungen/grundsaetze.md), [Sicherheit](komponenten/sicherheit.md) |
| §7 Daten | gespeicherte Daten, Status-Werte | [Backend → Daten](komponenten/backend.md#daten), [Battle-Ablauf](systeme/battle-ablauf.md) (Status) |
| §9 Sonderfälle | Offline, Abbruch, Doppeltipp, verweigerte Berechtigung, Check-in ohne Ziel | [Battle-Ablauf](systeme/battle-ablauf.md), [Real-Life-Challenges](systeme/real-life-challenges.md) |
| AC-01–18 | Abnahmekriterien | über die Zeilen oben; automatische Tests: [Befehle](befehle.md) |

## FSD veraltet (Code und Wiki gelten)

| FSD sagt | Heute (Code) | Wiki |
|---|---|---|
| Punkte +30/−20 mit 5 % je Rang (§8) | Trophäen: `30 + shift` / `20 + shift`, `shift = round(Abstand / 25)` (`TrophyMath.java` Z. 19–23) | [Liga und Trophäen](systeme/liga-trophaeen.md) |
| Konfliktstrafe zieht Punkte ab (FR-34) | Strafe geht auf **Coins**, nicht auf Trophäen (`BattleService.java` Z. 84–86) | [Liga und Trophäen](systeme/liga-trophaeen.md) |
| Wissen: erste richtige Antwort gewinnt (FR-23) | Liga-Wissen ist die **Quiz-Show** (4 Fragen à 15 s, Punkte) | [Quiz-Show](systeme/quiz-show.md) |
| Oberfläche nur Deutsch (§6) | App auch **Englisch** (String-Katalog) | [Englisch](entscheidungen/englisch.md) |
| Genaue Positionen im Radius (§7) | Koordinaten gerundet, Sichtbarkeit begrenzt, „Unsichtbar“ | [Karte](systeme/karte.md), [Sicherheit](komponenten/sicherheit.md) (A5) |
| Position regelmäßig senden (FR-10) | App sendet bei jedem GPS-Update per REST; 4-s-Abfrage stimmt, Server-Bewegungsmeldung höchstens alle 5 s | [Karte](systeme/karte.md) |
| Check-in ohne Ziel → normales Battle (§9) | nur Aufgeben möglich, kein normales Battle | [Real-Life-Challenges](systeme/real-life-challenges.md) |
| Sieben iPhone-Challenges (FR-24, AC-12) | zehn (dazu Länder-Kompass, Reaktions-Test, Zeitgefühl); Kamera-Farbe auf dem Server abgeschaltet | [Real-Life-Challenges](systeme/real-life-challenges.md) |
| Verweigerte Berechtigung: Funktion nicht nutzbar (§9) | keine eigene Meldung, Challenge schickt den schlechtesten Wert | [Real-Life-Challenges](systeme/real-life-challenges.md) |
| Gratis-Geschenk ohne Inhalt (FR-41, Frage 4) | Geschenk = Sticker | [Sticker](systeme/sticker.md), [Freunde](systeme/freunde.md) |
| Kategorie wählen, Challenge zufällig (FR-14) | Liga: Challenge wird ausgelost; **Friendly**: Kategorie und Challenge frei wählbar | [Battle-Ablauf](systeme/battle-ablauf.md), [Überblick](ueberblick.md) |
| Keine Android-Version (§2, §6) | Android-App im Bau (Branch `feature/android`) | [Android](komponenten/android.md) |
| Kein Push bei geschlossener App (§2) | Push über APNs (iOS) und FCM (Android) | [Backend → Push](komponenten/backend.md#push) |

**Offene Fragen aus FSD §12, inzwischen gelöst:** 3 Shop-Items (Wirkung geplant, Shop-Items in [Offene Punkte](offene-punkte.md)),
5 Push (eigenes Apple-Konto, Push läuft), 7 Datenbank bleibt bei Deploy (`schema-management=update`, [Backend](komponenten/backend.md#daten)),
8 Admin-Endpunkte mit Rolle `admin`, 9 WebSocket mit Keycloak-Login ([Sicherheit](komponenten/sicherheit.md) A2, A4).
Vom Code beantwortet: 1 Radius 200 m ([Karte](systeme/karte.md)), 2 Trophäen-Formel, 4 Geschenk = Sticker. Weiter offen: 10 Erkennung am Text,
11 Shake-Text 5 s statt 10 s, 12 Plausibilitätsgrenzen nur teilweise ([Real-Life-Challenges](systeme/real-life-challenges.md)).

## Nur im Wiki (nicht im FSD)

[Kopfgeld](systeme/kopfgeld.md), [Erzfeind](systeme/erzfeind.md), [Chaos-Stunde](systeme/chaos-stunde.md), [Figuren-Stufen](systeme/figuren-stufen.md),
[Sticker und Emotes](systeme/sticker.md), [Tagesaufgaben, Events, Hotspot-Check-in](systeme/aufgaben-events.md), Übungsmodus gegen Bot,
Melden und Blockieren, Bann und Konto löschen ([Sicherheit](komponenten/sicherheit.md)), [Android](komponenten/android.md), Push,
Dashboard-Seiten Feedback, Meldungen, Backups, Roadmap ([Dashboard](komponenten/dashboard.md)), Englisch, nächtliche Backups ([Deployment](komponenten/deployment.md)),
ausgebauter Co-op-Boss ([Riss-Wächter](entscheidungen/riss-waechter-ausgebaut.md)).
