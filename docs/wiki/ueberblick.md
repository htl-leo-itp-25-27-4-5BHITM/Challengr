---
titel: Überblick – was live ist, was als Nächstes kommt
stand: 2026-12-25 00:15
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

## Live (Stand 24.12.)

- **Backend** seit 23.12. 18:14 mit `fa789dc` (Messwerte gespeichert, Rückkehrzahlen, `X-App-Features`; davor `a3564bb`: Sichtbarkeit in drei Stufen, `3606626`: höchstens 3 gewertete Liga-Battles pro Paar und Tag, `866f32a`: Schutz Etappe A komplett, Kopfgeld und Chaos-Stunde pausiert).
- **Dashboard** seit 24.12. 23:35 mit `ddf2c32` (Design-Durchsicht, PR #206; davor `fa789dc`: Rückkehr-Karte, Datenschutzseite mit Messwerten und Nutzungstagen, `279f268`: Sichtbarkeit, Alter ab 14, `9c511df`: neues Aussehen). Keycloak-Theme mit Englisch seit 09.12.
- Neuestes Backup: `challengr-20261223-1812-vor-messwerte.sql.gz`. Details: [Deployment](komponenten/deployment.md).
- Aktueller Build: **`2612231920`** (23.12., 19:20: Sichtbarkeit wählen, Tageslimit der Liga, Mutproben nur bei Freunden, `X-App-Features`; Backend dafür war schon live). Hochgeladen für das interne Team,
  noch nicht der Gruppe „Schule“ zugewiesen. Die Gruppe hat noch `2612091527` (Englisch). Tester-Text: `docs/TESTFLIGHT_TESTER_TEXT.md`.
- **Git:** `main` ist der gemeinsame Stand. Karte mit weniger Pop-ups per PR #177 gemergt (10.12.), Android und Wiki per PR von `feature/android`.
  Neue Arbeit auf einem eigenen Branch und per PR nach `main` (GitHub-Insights zählt nur `main`).

## Als Nächstes

1. Build `2612231920`: Tester-Text eintragen, prüfen, dann der Gruppe „Schule“ zuweisen (Basti).
2. Android: Login am Emulator testen (Basti), dann Phase 2 (Karte) – [Android](komponenten/android.md).
3. Schutz Etappe B: Server und App sind fertig, Reste stehen in [Offene Punkte](offene-punkte.md).
4. Aufgaben für Basti (Push am iPhone, App-Review-Notiz, Bitwarden …) und Punkte vor dem Schultest: [Offene Punkte](offene-punkte.md).
5. Entscheidungen offen: nächste Figur, Feedback-Wünsche – [Offene Punkte](offene-punkte.md).

Doku außerhalb des Wikis: [Quellen](quellen.md). Material außerhalb des Repos (Präsentation, Sticker, Videos): [Material](material.md).

Schnellcheck ohne Lesen: `node scripts/pruefen.mjs` (unter 1 s) listet offene Punkte, Build-Ablauf und typische Fehler.
