---
titel: Überblick – was live ist, was als Nächstes kommt
stand: 2026-12-10
code: []
quellen: [docs/PROJEKT_STAND.md (bis 10.12.), log.md]
---

# Überblick

**Challengr:** ortsbasiertes Multiplayer-Spiel fürs iPhone (Android im Bau). Spieler in der Nähe sehen sich auf einer 3D-Karte und fordern sich heraus.
- **Liga** um Trophäen: [Quiz-Show](systeme/quiz-show.md) (4 Fragen à 15 s im 3D-Studio) oder Real-Life-Challenge, die das iPhone misst
  (Sprint, Lautstärke, Kompass, Schütteln, Liegestütze, Kamera, Check-in-Spot). Regeln: [Liga/Trophäen](systeme/liga-trophaeen.md).
- **Friendly:** Kategorie und Challenge frei wählbar, es geht um nichts („Geschafft“/„Aufgeben“); Quiz-Show auch als Friendly-Kachel.
- Dazu 10 freischaltbare 3D-Figuren (4 nur über Ränge der Trophy Road), Freunde, Geschenke, Shop (zu), Hotspot mit täglichem Check-in,
  Sticker/Emotes, Trophy Road, Profil, Tag/Nacht-Zyklus (nur Optik), [Kopfgeld](systeme/kopfgeld.md), [Erzfeind](systeme/erzfeind.md),
  [Chaos-Stunde](systeme/chaos-stunde.md), [Figuren-Stufen](systeme/figuren-stufen.md) mit geheimer Figur, Übungsmodus gegen einen Bot.
  Der Co-op-Boss ist ausgebaut ([Riss-Wächter](entscheidungen/riss-waechter-ausgebaut.md)).

**Ziel:** Öffentlicher TestFlight-Test an der eigenen Schule läuft (Link aktiv, viele Tester minderjährig). Danach App Store mit eigenem Server.

## Live (Stand 10.12.)

- **Backend** seit 10.12. ~11:06 mit `8fd681b` (Push für Android über FCM). Im Startlog ein harmloser Hibernate-DDL-Fehler zu `push_token.platform`,
  behoben in `9df242a`, kommt mit dem nächsten Deploy.
- **Dashboard** seit 10.12. ~10:00 mit `d1c05e4` („Konto löschen“). Keycloak-Theme mit Englisch seit 09.12.
- Neuestes Backup: `challengr-20261210-0941-vor-android-vorarbeit.sql.gz`. Details: [Deployment](komponenten/deployment.md).
- Aktueller Build: **`2612091527`** (09.12., Englisch, alle Englisch-Commits bis `6558584`), der Gruppe „Schule“ zugewiesen (10.12.).
- **Git:** iOS/Backend-Stand auf `feature/liga-modus`, per PR in `main` (zuletzt #176). Android auf `feature/android`.

## Als Nächstes

1. Android: Login am Emulator testen (Basti), dann Phase 2 (Karte) – [Android](komponenten/android.md).
2. Beim nächsten Backend-Deploy prüfen, ob der DDL-Fehler weg ist.
3. Aufgaben für Basti (Push am iPhone, App-Review-Notiz, Bitwarden …) und Punkte vor dem Schultest: [Offene Punkte](offene-punkte.md).
4. Entscheidungen offen: nächste Figur, Feedback-Wünsche – [Offene Punkte](offene-punkte.md).

Schnellcheck ohne Lesen: `node scripts/pruefen.mjs` (unter 1 s) listet offene Punkte, Build-Ablauf und typische Fehler.
