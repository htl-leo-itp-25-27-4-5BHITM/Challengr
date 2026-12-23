# Wiki-Index

Eine Zeile pro Seite. Erst hier die passende Seite suchen, dann nur die lesen. Jede Seite nennt im Kopf (`code:`, `quellen:`), wo man weiterliest.

## Start
- [ueberblick.md](ueberblick.md) – was Challengr ist, was live ist (Deploy, Build, Backup), was als Nächstes kommt
- [offene-punkte.md](offene-punkte.md) – alle offenen Punkte: Android, Aufgaben für Basti, vor dem Schultest, Entscheidungen, Feature-Ideen
- [befehle.md](befehle.md) – Tests, Deploy, TestFlight-Upload, kubectl/Backup, `pruefen.mjs`, String-Katalog, Quizfragen, Dashboard lokal
- [fsd-abgleich.md](fsd-abgleich.md) – Schul-FSD → Wiki-Seite je Punkt, wo das FSD veraltet ist, was nur im Wiki steht (fürs Sprint-Review)
- [log.md](log.md) – was wann gemacht wurde (ab 10.12.; davor `docs/projekt/CHRONIK.md`)

## Spielregeln (`systeme/`) – vor dem Code lesen
- [battle-ablauf.md](systeme/battle-ablauf.md) – Anfrage senden/annehmen/abbrechen, 60 s / 45 s / 10 min, Status-Werte, Ablehnungsgründe, genau einmal auswerten, Friendly
- [real-life-challenges.md](systeme/real-life-challenges.md) – alle iPhone-Challenges mit Dauer und Messwert, Erkennung am Text, Kategorien, Plausibilität, Berechtigungen
- [karte.md](systeme/karte.md) – 200-m-Radius, Rangfarben, Position per REST, 4-s-Abfrage, 300-m-Bewegungsmeldung, Rundung, Sichtbarkeit (alle / Freunde / niemand), Hotspot
- [freunde.md](systeme/freunde.md) – QR/AirDrop-Einladung, Anfragen, Banner, Entfernen, Geschenke, Profil-Inhalt, Badges
- [liga-trophaeen.md](systeme/liga-trophaeen.md) – eine Liga, Trophäen-Formel (`TrophyMath`), Ränge, was nicht zählt
- [quiz-show.md](systeme/quiz-show.md) – Ablauf, Punkte, Fragen-Auswahl, Englisch, Glitch-Zähler
- [kopfgeld.md](systeme/kopfgeld.md) – wer es trägt, Bonus-Trophäen, Push, Kopfgeldjäger-Skin
- [erzfeind.md](systeme/erzfeind.md) – häufigster Gegner mit Bilanz (nur Anzeige)
- [chaos-stunde.md](systeme/chaos-stunde.md) – tägliche Sonderregel, aus dem Datum berechnet
- [figuren-stufen.md](systeme/figuren-stufen.md) – Stufen 1–10 je Figur, Freischaltung, geheime Figur, neue Figur: Backend vor App
- [aufgaben-events.md](systeme/aufgaben-events.md) – Tagesaufgaben, Events, Check-ins, Tages-Serie
- [sticker.md](systeme/sticker.md) – Sammeln, Senden, Drops, Album, Geschenke

## Komponenten (`komponenten/`)
- [backend.md](komponenten/backend.md) – Quarkus, Keycloak-Clients und Rollen, Push (APNs, FCM), Daten
- [ios.md](komponenten/ios.md) – iOS-App, Bundle-IDs, Apple-Konto, TestFlight-Gruppen, Update-Regel
- [design-ios.md](komponenten/design-ios.md) – Knöpfe, Schriftstufen, Eckenradien, Farben: welcher Baustein wofür
- [android.md](komponenten/android.md) – Android-Stand kurz, Firebase, Google Play, Keycloak-Client
- [dashboard.md](komponenten/dashboard.md) – Seiten (Feedback, Meldungen, Backups), Roadmap mit „Abgleichen“
- [deployment.md](komponenten/deployment.md) – Leo Cloud, Keycloak-Einstellungen, Backups, wo Passwörter und Secrets liegen, Git-Branches
- [sicherheit.md](komponenten/sicherheit.md) – TestFlight-Sicherheits-Checkliste A1–B5, Bann

## Stolperfallen (`stolperfallen/`) – vor Deploy, Upload, Tests lesen
- [testflight.md](stolperfallen/testflight.md) – Upload-Fehler „Failed to Use Accounts“; Reihenfolge: neue Challenges/Nachrichtentypen App vor Backend, Figuren/Skins/Sticker Backend vor App
- [backend.md](stolperfallen/backend.md) – Pfad-Konflikte, Push-`loc-key`, Server-Texte, Prod-Wächter, Spaltennamen, `kubectl apply`
- [dashboard.md](stolperfallen/dashboard.md) – CSS `error`, NG0100, `package-lock.json`, Screenshots lokal
- [app-swift.md](stolperfallen/app-swift.md) – Englisch trotz Katalog, `nonisolated final class`, Intro-Timer, Karte
- [figuren-3d.md](stolperfallen/figuren-3d.md) – keine eigenen Shader, Figuren-Pipeline, Skin-Export-Index
- [sticker-skins.md](stolperfallen/sticker-skins.md) – neuer Sticker oder Skin: welche Listen, Reihenfolge
- [features-testen.md](stolperfallen/features-testen.md) – Chaos-Stunde, Übungsmodus, Tag/Nacht, Push im Simulator, Glitch
- [test-setup.md](stolperfallen/test-setup.md) – TestHarness, zwei Simulatoren, UI-Tests, Ports, Demo-Schalter
- [repo-claude.md](stolperfallen/repo-claude.md) – nicht committen, Projektordner, Claude-Sicherheitsgrenzen

## Entscheidungen (`entscheidungen/`)
- [grundsaetze.md](entscheidungen/grundsaetze.md) – Schule nicht nennen, Minderjährige, Commit/Push, Live-DB
- [punkte-vs-trophaeen.md](entscheidungen/punkte-vs-trophaeen.md) – warum die App nur Trophäen zeigt
- [riss-waechter-ausgebaut.md](entscheidungen/riss-waechter-ausgebaut.md) – Co-op-Boss raus, wo die Sicherung liegt
- [englisch.md](entscheidungen/englisch.md) – was bei englischer App bewusst deutsch bleibt

## Sonstiges
- [quellen.md](quellen.md) – alle Doku-Dateien außerhalb des Wikis (Pläne, Chronik, Android, Audit, Schule) mit „Lesen, wenn …“
- [material.md](material.md) – Präsentation, WhatsApp-Sticker, Konzepte, Demo-Videos außerhalb des Repos
