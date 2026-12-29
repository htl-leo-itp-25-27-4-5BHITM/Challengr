---
titel: Überblick – was live ist, was als Nächstes kommt
stand: 2026-12-29
code: []
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), log.md]
---

# Überblick

**Challengr:** ortsbasiertes Multiplayer-Spiel fürs iPhone (Android im Bau). Spieler in der Nähe sehen sich auf einer 3D-Karte und fordern sich heraus.
- **Liga** um Trophäen: [Quiz-Show](systeme/quiz-show.md) (4 Fragen à 15 s im 3D-Studio) oder Real-Life-Challenge, die das iPhone misst
  (Lautstärke, Kompass, Schütteln, Liegestütze, Reaktion, Zeitgefühl; Sprint nur im Friendly). Regeln: [Liga/Trophäen](systeme/liga-trophaeen.md).
- **Friendly:** Kategorie und Challenge frei wählbar, es geht um nichts („Geschafft“/„Aufgeben“); Quiz-Show auch als Friendly-Kachel.
- Dazu 10 freischaltbare 3D-Figuren (4 nur über Ränge der Trophy Road), Freunde, Geschenke, Shop (zu), Hotspot mit täglichem Check-in,
  Sticker/Emotes, Trophy Road, Profil, Tag/Nacht-Zyklus (nur Optik), [Kopfgeld](systeme/kopfgeld.md) (pausiert), [Erzfeind](systeme/erzfeind.md),
  [Chaos-Stunde](systeme/chaos-stunde.md) (pausiert), [Figuren-Stufen](systeme/figuren-stufen.md) mit geheimer Figur, Übungsmodus gegen einen Bot.
  Der Co-op-Boss ist ausgebaut ([Riss-Wächter](entscheidungen/riss-waechter-ausgebaut.md)).

**Ziel:** Öffentlicher TestFlight-Test an der eigenen Schule läuft (Link aktiv, viele Tester minderjährig). Danach App Store mit eigenem Server.

## Live (Stand 29.12.)

- **Backend** seit 29.12. 19:02 mit `3bc8ada` (FCM-Feld `from_id`, andere eigene Anfragen beim Battle-Start zurückgezogen, ersetzte Verbindung mit Code 4001; seit 18:42 mit `7920f4f`: Kompass-Ausschluss über `X-App-Features`, gleichzeitige Buchungen, eigene Quiz-Antwort nach Neustart).
- **Dashboard** seit 29.12. 18:45 mit `7920f4f` (Menü am Handy, Datenmodell). Keycloak-Theme mit Englisch seit 09.12.
- Nachgeliefertes Battle-Ergebnis ([Battle-Ablauf](systeme/battle-ablauf.md#verbindung-weg-oder-zweites-handy)) am Server live seit 29.12. 19:26, auf dem iPhone mit dem nächsten Build. Noch nicht live: die neue Datenschutzseite.
- Neuestes Backup: nächtliches Auto-Backup vom 29.12. (Volume); neuestes lokales `challengr-20261223-1812-vor-messwerte.sql.gz`. Details: [Deployment](komponenten/deployment.md).
- Aktueller Build: **`2612231920`** (23.12., 19:20: Sichtbarkeit wählen, Tageslimit der Liga, Mutproben nur bei Freunden, `X-App-Features`; Backend dafür war schon live). Hochgeladen für das interne Team,
  noch nicht der Gruppe „Schule“ zugewiesen. Die Gruppe hat noch `2612091527` (Englisch). Tester-Text: `docs/TESTFLIGHT_TESTER_TEXT.md`.
- **Git:** `main` ist der gemeinsame Stand. Karte mit weniger Pop-ups per PR #177 gemergt (10.12.), Android und Wiki per PR von `feature/android`.
  Die Arbeit vom Abend des 29.12. liegt auf `feature/abend-29-12`.
  Neue Arbeit auf einem eigenen Branch und per PR nach `main` (GitHub-Insights zählt nur `main`).

## Als Nächstes

1. Build `2612231920`: Tester-Text eintragen, prüfen, dann der Gruppe „Schule“ zuweisen (Basti).
2. Android: Test am echten Handy (Login, Push) und Upload-Schlüssel anlegen (Basti) – [Android](komponenten/android.md).
3. Datenschutzseite gegenlesen (Basti), dann Dashboard und Backend deployen und einen iOS-Build hochladen.
4. Schutz Etappe B: Server und App sind fertig, Reste stehen in [Offene Punkte](offene-punkte.md).
5. Aufgaben für Basti (Push am iPhone, App-Review-Notiz, Bitwarden …) und Punkte vor dem Schultest: [Offene Punkte](offene-punkte.md).
6. Entscheidungen offen: nächste Figur, Feedback-Wünsche – [Offene Punkte](offene-punkte.md).

Doku außerhalb des Wikis: [Quellen](quellen.md). Material außerhalb des Repos (Präsentation, Sticker, Videos): [Material](material.md).

Schnellcheck ohne Lesen: `node scripts/pruefen.mjs` (unter 1 s) listet offene Punkte, Build-Ablauf und typische Fehler.
