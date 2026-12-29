---
titel: Admin-Dashboard
stand: 2026-12-29 20:52
code:
  - Dashboard/src/app
  - Dashboard/src/app/app-routing-module.ts
  - Dashboard/src/app/core/ui/ui.ts
  - Backend/challengrbackend/src/main/java/boundary/ChallengeRessources.java
  - Backend/challengrbackend/src/main/java/boundary/AdminBanResource.java
  - Backend/challengrbackend/src/main/java/boundary/AdminErdResource.java
  - Dashboard/src/app/features/erd/erd.ts
  - Backend/challengrbackend/src/main/java/boundary/AdminRoadmapResource.java
  - Backend/challengrbackend/src/main/java/control/BackupService.java
  - scripts/roadmap-commits.mjs
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), docs/projekt/CHRONIK.md]
---

# Admin-Dashboard

Ordner `Dashboard/`. Angular 21 mit SSR (Node-Server), Keycloak-Login (PKCE, Rolle `admin`), liefert auch `/datenschutz.html`, `/privacy.html`,
`/konto-loeschen.html` und `/delete-account.html` aus. Adresse: `https://it220257.cloud.htl-leonding.ac.at/`.
Stolperfallen: [Dashboard](../stolperfallen/dashboard.md). Lokal ansehen: [Befehle](../befehle.md).

## Aussehen

- **Mischung aus ruhig und Plakat** (Entscheidung Basti 23.12.): heller Grund, rote Seitenleiste, weiße Flächen für Daten; verspielt nur Kopf und Zahlen (schräges gelbes Band, Bree Serif, stehende Figuren, Siegertreppe, Stempel). Keine Emojis.
- Farben und Bausteine in `src/styles.css`, gemeinsame Teile der Werkzeug-Seiten in `features/admin-tools.css`. Rot für Aktionen und Links, Gelb nur als Fläche mit dunkler Schrift (Kopf, Trophäen). Titel und Zahlen Bree Serif (nur ein Schnitt, kein Fett), Text Figtree.
- **Seitenkopf** `.hero`: die Figur rechts kommt aus `style="--fig: url(/figuren/ganz/<id>.png)"` (Ganzkörper, 300 px, aus `Character3D/app_modelle/*_full.png`; Glitch und Crash-Dummy haben nur das Porträt, dort `--fig-size: 112px`) und steht auf der ersten Karte, darum Knöpfe und Filter in den Kopf legen, nicht darunter. **Stempel** `.stamp` nur für etwas, das jemand erledigen muss.
- Keine Kopfleiste: Marke, Menü (Spielbetrieb, Inhalte, Projekt) und Konto stehen in der Seitenleiste (`core/layout`), auf schmalen Fenstern in einer festen Kopfzeile.
- **Handy (bis 860 px):** Die rote Kopfzeile bleibt oben stehen, der Knopf „Menü“ klappt alle Punkte und das Konto auf. Seitenfenster und Vollbild (`position: fixed`) brauchen `top: var(--topbar)` (`styles.css`), sonst verschwindet ihr Kopf darunter. Spieler zeigt Liste oder Detail, nie beides. Die Roadmap startet mit dem Board, weil der Zeitstrahl zu schmal ist. Das Datenmodell stellt die Bereiche untereinander in voller Breite, lässt Linien und Zoom weg; Beziehungen stehen nach dem Antippen im Detail. Die Grenze steht in `erd.css` und in `isNarrow()` (`erd.ts`), beide gemeinsam ändern.
- **Kennzahlen** auf allen Seiten gleich: eine Leiste `.card.kpis` mit `.kpi` (Beschriftung, Zahl, kleine Zeile) aus `src/styles.css`, für 3, 4 oder 5 Werte `kpis--3` bis `kpis--5`.
- **Gemeinsame Bausteine** (`core/ui/ui.ts`):
  - `<app-load-error>`: Laden fehlgeschlagen, mit „Nochmal versuchen“. Leere Listen und Nullen in dem Fall ausblenden, sonst sieht ein Serverfehler wie „keine Daten“ aus.
  - `<app-confirm>`: Knopf mit Rückfrage an Ort und Stelle. Pflicht für alles, was Spieler sofort merken oder was weg ist (Sperren in Meldungen, Event löschen, Ankündigung veröffentlichen/beenden, eigenen Ort abschalten).
  - `<app-dialog>`: Fenster zum Anlegen und Bearbeiten (Quizfrage, Challenge, Event). Schließt mit X, Escape oder „Abbrechen“, nicht beim Klick daneben. Roadmap-Stories nutzen weiter ihr Seitenfenster.
  - `.switch` (`styles.css`): Umschalter für Zeitraum und Filter, Zahl im `<span>`.
- „+ Neue …“ steht immer im gelben Kopf. Bei Wissensfragen ist nie eine richtige Antwort vorausgewählt.
- **Neue Figur:** Name in `FIGURES` (`core/figure/figure.ts`) und Porträt `public/figuren/<id>.png` (112 px) ergänzen, sonst steht nur der Anfangsbuchstabe da. Neuer Rang: `RANK_COLOR_BY_NAME` in derselben Datei.

## Seiten

- **Analysen** unter `/`. Tagesaktivität (`player_activity`) erst seit 16.10. erfasst, Verläufe davor aus Battles/Check-ins nachgerechnet.
  **Rückkehr** nach 1, 7 und 28 Tagen (`control/Retention.java`): nur Konten mit Anlegedatum (seit 16.10.) und nur, wenn der Tag schon ganz vorbei ist. „Genau an dem Tag“ ist die übliche
  Kennzahl, „an dem Tag oder später“ zeigt bei wenigen Spielern mehr. Gelöschte Konten fehlen, die Quote ist dadurch etwas zu gut. Unabhängig vom gewählten Zeitraum.
- **Spieler** unter `/users`: Suche nach Name oder ID, Sortierung nach Trophäen, Name oder zuletzt gesehen (`features/users/users.ts` Z. 276),
  Zähler aktiv/gesperrt; **Sperren** mit Dauer und Grund und **Entsperren** (`POST /api/admin/players/{id}/ban|unban`, `AdminBanResource`),
  Gesperrte kommen an keinen Endpunkt mehr und werden vom WebSocket getrennt ([Sicherheit](sicherheit.md)).
- **Challenges** unter `/challenges`: alle Challenges auflisten und neue anlegen (`GET|POST /api/challenges`, nur Rolle `admin`, `ChallengeRessources.java` Z. 30–67).
  Pflicht: Text und bestehende Kategorie; bei **Wissen genau 4 Antworten und `correctIndex` 0–3**, sonst HTTP 400. Die richtige Antwort sieht nur das Dashboard.
  Die erste Kategorie ist beim Öffnen gewählt.
  Kategorien: [Real-Life-Challenges](../systeme/real-life-challenges.md#kategorien).
- **Datenmodell (ERD)** unter `/erd`: alle Tabellen der JPA-Entitäten (keine Keycloak-Tabellen), nach Bereich gruppiert, mit Zeilenzahl. Am Desktop drei Spalten mit je zwei Bereichen übereinander (`COLUMNS`), Spieler in der Mitte. Linien = echte Fremdschlüssel (durchgezogen) oder logische Beziehungen (gestrichelt, nur ID-Spalte ohne FK, erkannt am Spaltennamen in `AdminErdResource.LOGICAL`). Hover hebt Nachbarn hervor, Klick öffnet Spalten, Verweise und die ersten 50 Zeilen (Binärdaten und Push-Tokens maskiert). Suche, „Nur Schlüssel“, Zoom. Startet mit „Nur Schlüssel“ in voller Breite bei 100 %, nur unter 760 px Platz (`MIN_CANVAS_WIDTH`) kleiner, und folgt dem Fenster, bis man selbst zoomt; „Einpassen“ schaltet das wieder ein. Endpunkte `/api/admin/erd`, `/api/admin/erd/table/{table}`; Bereiche stehen in `Dashboard/src/app/features/erd/erd.ts` (`GROUPS`), neue Tabellen landen unter „Sonstiges“.
- **Feedback** unter `/feedback` mit PDF-/ZIP-Export. TestFlight-Feedback läuft über den App-Store-Connect-API-Schlüssel „Challengr Dashboard“
  (Rolle Developer, Key-ID `5837P8K647`, Issuer-ID `e9807cf3-c20e-4a1d-b21e-036f205c8e5d`, beide nicht geheim; die .p8 liegt im Secret `challengr-asc`).
  Ablauf: „Markdown (ZIP)“ herunterladen → Agent `feedback-sichter` → im Dashboard abhaken.
- **Meldungen** unter `/reports` (Melden/Blockieren aus der App).
- **System → Backups:** `BackupService` sichert seit 24.10. jede Nacht um 3:00 ins Volume `challengr-backup-pvc`. Zurückspielen nur per Hand ([Befehle](../befehle.md)).
- **Konto löschen** (`DELETE /api/admin/accounts/{id}`, live seit 10.12.).
- **Quizfragen** unter `/quiz`: lädt alle Fragen einmal und filtert, zählt und sucht im Browser (40 auf einmal). Startet mit „Gemeldet“, wenn es Meldungen gibt, sonst mit „Alle“.
- `/users?id=<Spieler-ID>` öffnet direkt einen Spieler (Link aus den Meldungen).
- Außerdem Korrekturen mit Protokoll, Events, Orte/Heatmap, Ankündigungen.

## Roadmap (`/roadmap`)

- Ansichten **Zeitstrahl** (Start: Balken je Story, Bereiche als Zeilen, Sprints/Sommer/TestFlight/Geplant, Meilensteine, „Heute“, Zoom),
  **Board** (Status-Kreise, Prioritäts-Balken wie in Linear), **Chronik** (Sprints und Monate, Diagramm je Bereich), **Dokumente**.
  Filter (Bereich, Tags), Seitenleiste mit Eigenschaften, Unterpunkten, Commits als Git-Verlauf und Dokumenten. Stunden sind bewusst raus (03.12.).
- Stories mit Tasks aus GitHub (Sprint 1–14), Stand im Code geprüft. Offene GitHub-Reste: #115, #124, #69.
- Dokumente (Tabelle `roadmap_doc`): Entscheidung, Zusammenfassung, Protokoll, Anleitung, Sonstiges; höchstens 8 MB, HTML/SVG nie direkt anzeigen.
- Knopf **„Repo abgleichen“** (`POST /api/admin/roadmap/sync`, erst Vorschau) holt den Stand aus `roadmap-start.json`/`roadmap-docs.json`:
  legt Fehlendes an, hakt ab, füllt leere Felder, überschreibt nie. Wer eine Story löschen will, muss sie auch aus `roadmap-start.json` nehmen.
- Commits pro Story: `node scripts/roadmap-commits.mjs` → `roadmap-commits.json` committen, Backend deployen. Neue Features brauchen eine Regel in `REGELN` im Skript.
- Live-Stand 03.12.: 53 Stories, 26 Dokumente.
