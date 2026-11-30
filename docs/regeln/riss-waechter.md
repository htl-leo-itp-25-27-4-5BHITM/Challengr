# Riss-Wächter (Co-op-Boss)

Übermächtiger Boss an einem öffentlichen Ort. Er braucht mindestens zwei Kämpfer vor Ort, hat 6000 Leben und 3 Minuten Kampfzeit. Belohnung: Riss-Splitter (schalten Boss-Skins frei) und Coins. Alles liegt nur im Speicher: nach einem Server-Neustart sind alle Risse weg.

## Regeln
- WENN zwischen 15:00 und 20:00 (Wien) die 5-Minuten-Prüfung läuft (erste nach 2 min), weniger als 3 Risse offen sind UND ein Zufall mit 25 % trifft, DANN versucht der Server einen Riss zu öffnen.
- WENN ein Spieler in den letzten 10 min aktiv war, nicht unsichtbar ist, einen Standort hat und ein zweiter aktiver Spieler (Übungs-Bot zählt nicht) höchstens 1000 m entfernt ist, DANN erscheint der Riss am nächsten öffentlichen Ort (OSM-Check-in-Punkt) bei diesem Spieler, der keinen anderen offenen Riss näher als 2 km hat. Gibt es keinen, probiert der Server den nächsten Spieler (zufällige Reihenfolge).
- WENN die App `GET /api/bosses/nearby` ruft, DANN sieht der Spieler alle noch nicht beendeten Risse im Umkreis von 3000 m um seine Server-Position, dazu seine Riss-Splitter.
- WENN ein Spieler beitritt (`boss-join`), DANN prüft der Server seine eigene gespeicherte Position: höchstens 250 m zum Riss, sonst `boss-rejected` („Du bist zu weit weg …“). Beitritt geht auch mitten im Kampf, nicht nach Sieg/Flucht.
- WENN 2 Kämpfer beigetreten sind (`WAITING`), DANN startet der Kampf (`FIGHT`): Kampfzeit 3 min, erste Schwachstelle nach 5 s, erste Riss-Frage nach 20 s.
- WENN ein Kämpfer tippt/schüttelt (`boss-hit` mit `units`), DANN macht er 3 Schaden je Einheit, höchstens 20 pro Sekunde und Spieler; nur in `FIGHT` und `RAGE`.
- WENN die Schwachstelle (alle 10 s, 2 s Zeit) rechtzeitig getroffen wird (`boss-crit`), DANN 120 Schaden, je Spieler und Schwachstelle einmal.
- WENN die Riss-Frage (Wissensfrage, alle 30 s, 8 s Zeit) beantwortet wird (`boss-answer`), DANN richtig = 200 Schaden, falsch = Boss heilt 100; je Spieler einmal.
- WENN die Leben auf 50 % (3000) fallen, DANN `RAGE`: nach 3 s und dann alle 15 s ein Riss-Schlag mit 1,5 s Ausweichfenster (`boss-dodge`).
- WENN ein Kämpfer dem Riss-Schlag nicht ausweicht, DANN heilt der Boss 150 je Kämpfer und dieser macht 10 s lang nur halben Schaden (Treffer und Schwachstelle, nicht Fragen).
- WENN die Leben auf 10 % (600) fallen, DANN `FINALE`: 6 s lang schreien alle (`boss-scream` mit dB, höchster Wert zählt); Hits, Schwachstellen und Fragen sind aus.
- WENN nach 6 s mindestens 2 Kämpfer mit ≥ -25 dB geschrien haben, DANN Sieg (Leben 0), SONST brüllt er zurück: Leben = 25 % (1500), zurück in `RAGE`, erster Schlag nach 3 s.
- WENN die Kampfzeit abläuft (und nicht gerade `FINALE`), DANN entkommt er (`ESCAPED`), keine Belohnung.
- WENN der Boss besiegt wird, DANN bekommt jeder Kämpfer im Set 10 + round(10 · eigener Schaden / Gesamtschaden) Riss-Splitter (10–20) und 50 Coins (`points`); `boss-end` meldet auch Schaden, Platz (1 + Zahl der Kämpfer mit mehr Schaden) und Kämpferzahl.
- WENN ein Riss nicht beginnt (`WAITING`) und 30 min vergehen, DANN wird er ohne Meldung entfernt.

## Zahlen
| Was | Wert |
|---|---|
| Leben | 6000 |
| Schaden je Einheit / Deckel | 3 / 20 pro s und Spieler |
| Schwachstelle | 120, alle 10 s, 2 s |
| Riss-Frage | +200 richtig, -100 falsch (heilt), alle 30 s, 8 s |
| Riss-Schlag | alle 15 s, 1,5 s Fenster, Strafe: 150 Heilung + 10 s halber Schaden |
| Finale | 6 s, ≥ 2 Schreie ≥ -25 dB |
| Kämpfer min. | 2 |
| Beitrittsradius | 250 m |
| Lebensdauer wartend | 30 min |
| Belohnung | 10–20 Splitter + 50 Coins |
| Boss-Skin | `ragnar-kristall` (Kristall-Ragnar) ab 60 Splitter |

## Sonderfälle
- Es gibt keine Selbstheilung. Der Klassen-Kommentar („heilt sich schneller, als ein Spieler Schaden machen kann“) ist veraltet; allein geht es nicht, weil der Kampf erst mit 2 Kämpfern beginnt und das Finale 2 Schreie braucht.
- Phasenwechsel laufen in einem Schritt: ein Treffer kann von `FIGHT` direkt über `RAGE` ins `FINALE` führen; Leben 0 in `FIGHT`/`RAGE` ist ebenfalls ein Sieg ohne Finale.
- Im `FINALE` zählt die Kampfzeit nicht. Nach dem Brüllen (zurück in `RAGE`) gilt sie wieder: ist sie schon vorbei, entkommt er beim nächsten Tick.
- Kämpfer werden nie entfernt (kein Verlassen, Verbindungsabbruch egal): Riss-Schlag-Strafe und Belohnung treffen auch sie, auch mit 0 Schaden.
- Der Deckel von 20/s zählt den schon halbierten Schaden: wer geschwächt ist, kann pro Paket mehr „Einheiten“ loswerden, bevor der Deckel greift.
- Ausweichen gilt nur im Fenster; `dodged` wird bei jedem neuen Schlag geleert.
- Nach Ende bleibt der Boss 30 s im Speicher (gilt nicht mehr als offen). Dashboard „Schließen“ entfernt ihn sofort, Kämpfer sehen „entkommen“.
- Riss-Fragen kommen nur aus Fragen der Kategorie „Wissen“ mit Antwort-Index; gibt es keine, entfällt die Frage.
- Datenschutz: ohne öffentlichen Ort heißt der Riss „Riss-Punkt“ und liegt auf gerundeter Position (`LocationPrivacy.coarse`); Dashboard-Kandidaten haben keine Koordinaten.
- Dashboard (nur Rolle `admin`): „Riss hier öffnen“ (`POST /api/admin/bosses/spawn {playerId}`) nimmt zuerst einen temporären Checkpoint ≤ 300 m, dann den nächsten öffentlichen Ort; „Checkpoint 30 min“ / „Checkpoint + Riss“ (`/checkpoints`, Check-in-Punkt „Riss-Punkt“ 30 min, 80 m Radius); Spieler ohne Standort: 409. Audit: `BOSS_SPAWN`, `BOSS_CLOSE`, `CHECKPOINT_NEW`, `CHECKPOINT_END`. Zum Testen auch `POST /api/bosses/spawn {place, latitude, longitude}` (admin).
- App: Swipe zur Seite zum Ausweichen; die App beendet das Fenster 0,15 s früher als der Server (`slamSafety`). Die -25-dB-Marke der App (35/60 des Pegels) entspricht dem Server-Wert. Die App lädt `nearby` bei jeder Aktualisierung der Spieler auf der Karte und nach einem Kampf (`MapView.swift:2854`).
- Keine Push-Mitteilung für neue Risse; nur Banner auf der Karte, wenn `nearby` einen neuen Riss liefert (nicht im Vollbild).

## Wo im Code
- Backend: `control/RiftBossService.java` (alle Zahlen, `maybeSpawn`, `join`, `hit`, `crit`, `answer`, `dodge`, `scream`, `updatePhase`, `tick`, `end`, `spawnNear`, `createCheckpoint`), `boundary/BossResource.java` (`/api/bosses/nearby`, `/spawn`), `boundary/AdminBossResource.java`, `boundary/GameSocket.java:235-240` und `:270` (WebSocket `boss-*`), `control/CharacterCatalog.java` (SHARDS), `control/LandmarkService.java:76` (`near`, 1500 m)
- Dashboard: `Dashboard/src/app/features/bosses/bosses.html` und `.ts`
- App: `Services/RiftBoss.swift` (Nachrichten, `joinRadius`), `Views/BossFightView.swift`, `Views/MapView.swift:2041` (Beitritts-Karte „Kämpfen“), `:2095` (`refreshBosses`)

## Hängt zusammen mit
Figuren-Stufen (Boss-Skin, Splitter), Orte/Check-ins (Landmarks, Checkpoints), Quiz (Fragen-Pool), Dashboard
