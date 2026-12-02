# Performance und Lasttest

Wie man misst, ob der Server viele Spieler gleichzeitig aushält, was die Messungen am 02.12.2026 ergeben haben,
was daraufhin verbessert wurde und was als Nächstes helfen würde.

## 1. Lasttest mit simulierten Spielern

`scripts/lasttest/lasttest.mjs` startet beliebig viele Bots (Node 22+, keine Zusatzpakete). Jeder Bot macht, was die App macht:
Konto anlegen, WebSocket öffnen, alle 4 s „Spieler in der Nähe“ laden, alle 10 s den Standort schicken, jede Minute die
Chaos-Stunde prüfen. Dazwischen fordern sich die Bots gegenseitig heraus (Liga-Quiz-Show oder Friendly), nehmen an,
antworten zufällig und warten auf das Ergebnis – über denselben WebSocket-Weg wie die App.

**Nur gegen ein lokales Test-Backend**, nie gegen die Leo Cloud: das Skript bricht bei allem außer `localhost` ab, und die
Bots melden sich über den Test-Login (`X-Player-Id`) an, den es nur im Profil `dev`/`test` gibt.

```bash
# Terminal 1: Test-Backend (Kopie des Repo-Backends, H2 im Speicher, als Jar ohne Dev-Modus, Port 8090)
./scripts/lasttest/backend-starten.sh

# Terminal 2: 1000 Bots, 25 pro Ort (40 „Klassen“ 1 km auseinander), 60 s Anlauf, 3 min Hauptphase
node scripts/lasttest/lasttest.mjs --bots 1000 --anlauf 60 --dauer 180

# schlimmster Fall: alle auf einem Fleck (Schulhof)
node scripts/lasttest/lasttest.mjs --bots 1000 --gruppe 1000 --anlauf 60 --dauer 120
```

Weitere Optionen: `--modus quiz|friendly|gemischt`, `--pause 10` (Sekunden zwischen Herausforderungen), `--url`, `--out`.
Für jeden Lauf das Backend neu starten (leere Datenbank), sonst zählen die Bots vom letzten Lauf mit.

**Ausgabe:** alle 10 s eine Zeile (online, im Battle, fertige Battles, nearby p95, Quiz-Verspätung p95), am Ende Antwortzeiten
(p50/p95/p99/max) pro Endpunkt, WebSocket-Fehler, Battles (angefragt/angenommen/fertig/hängengeblieben, Ablehnungsgründe)
und eine Ampel. Der Bericht liegt als JSON in `scripts/lasttest/ergebnisse/` (nicht im Repo).

Was die Werte bedeuten:
| Wert | Bedeutung | gut, wenn |
|---|---|---|
| nearby / PUT p95 | Antwortzeit der häufigsten Anfragen der Karte | < 500 ms |
| Anfrage → Bestätigung | Server legt das Battle an und antwortet über den WebSocket | < 200 ms |
| Beide geantwortet → Auflösung | Server wertet eine Quiz-Runde aus | < 200 ms |
| Verspätung nach Auflösung | wie viel später als die geplanten 3,5 s die nächste Frage bzw. das Ergebnis kommt – zeigt, ob die zeitgesteuerten Abläufe hinterherhinken | < 1 s |
| hängengeblieben | Battle nach 2 min nicht fertig | 0 |

„Spieler ist gerade in einem Battle“ bei den Ablehnungen ist gewollt (Bots fordern auch beschäftigte Bots heraus).

## 2. Ergebnisse (02.12.2026, MacBook mit 8 Kernen, Test-Backend mit H2)

| Szenario | Stand | nearby p95 / p99 | PUT p95 / p99 | Anfrage→Bestätigung p95 | Verspätung erste Frage p95 / p99 | Fehler |
|---|---|---|---|---|---|---|
| 1000 Bots, 25 pro Ort | vorher | 10 / 88 ms | 8 / 99 ms | 6 ms | 6 / 143 ms | 0 |
| 1000 Bots, alle an einem Ort | vorher | 231 / 689 ms | 219 / 1520 ms | 90 ms | 102 / 571 ms | 0 |
| 1000 Bots, alle an einem Ort | nachher | 109 / 483 ms | 151 / 600 ms | 32 ms | 35 / 239 ms | 0 |

In jedem Lauf: alle 1000 WebSockets stabil, bis zu ~370 Quiz-Shows gleichzeitig, 1300–1800 fertig gespielte Battles,
kein Battle hängengeblieben. **Fazit:** 1000 gleichzeitige Spieler schafft das Backend; eng wird es nur, wenn sehr viele an
einem Fleck stehen, weil dann jede nearby-Anfrage alle Spieler im 300-m-Umkreis lädt.

Einschränkungen: H2 statt Postgres, Bots und Server auf demselben Rechner, keine echten Handynetze. Die Leo-Cloud-Pods haben
weniger CPU als ein MacBook – die Zahlen sind ein Vergleich vorher/nachher, keine Garantie für den Betrieb. Realistischer:
dasselbe Skript gegen ein Backend mit Postgres in Docker (Profil `dev`, `docker run -p 5432:5432 -e POSTGRES_PASSWORD=postgres postgres:16`).

## 3. Was verbessert wurde

| Stelle | Problem | Lösung |
|---|---|---|
| `GameSocket` Logging | `System.out.println` bei jeder Nachricht und jedem Versand – die Konsole ist synchronisiert, alle Threads warten aufeinander | Logger auf DEBUG, nur seltene Ereignisse (Login abgelehnt, Session ersetzt, Fehler) bleiben sichtbar |
| `GameSocket` Scheduler | Quiz-Runden, Ergebnisse, Bot-Züge und Timeouts liefen im **einzigen** Scheduler-Thread, inklusive Datenbank-Schreiben – viele Quiz-Shows warteten aufeinander | Scheduler stößt nur noch an, ausgeführt wird im Worker-Pool |
| `GameSocket.onClose` | durchsuchte alle Sessions | direkt über die Zuordnung Session → Spieler |
| `RankRepository` | nearby lud für jeden der bis zu 30 Spieler alle Ränge neu aus der Datenbank (bis zu 30 Abfragen pro Anfrage) | Ränge einmal laden und merken (ändern sich nur beim Start) |
| Tabelle `battle` | keine Indizes auf `from_player_id`, `to_player_id`, `status` (Postgres legt für Fremdschlüssel keine an) – jede Battle-Abfrage eines Spielers las die ganze Tabelle | drei Indizes (legt Hibernate beim nächsten Deploy an) |
| Figuren-Freischaltung, Statistik | alle fertigen Battles eines Spielers samt Gegnern und Challenges geladen, nur um zu zählen | `COUNT`-Abfragen in der Datenbank |

## 4. Was als Nächstes helfen würde

1. **nearby ohne Datenbank:** Positionen der aktiven Spieler im Speicher halten (Gitter aus ~300-m-Zellen) statt bei jeder
   Anfrage den Umkreis aus der Tabelle zu lesen. Größter Hebel für den Schulhof-Fall.
2. **Weniger Anfragen aus der App:** nearby nur alle 4 s *oder* nach einem WebSocket-Positions-Event, nicht beides; Standort nur
   schicken, wenn man sich mehr als ~10 m bewegt hat.
3. **Sperr-Prüfung zwischenspeichern:** `BanEnforcementFilter` liest bei jeder Anfrage den Spieler aus der Datenbank.
4. **Datenbank-Verbindungen:** Agroal-Pool (Standard 20) und Worker-Pool (8) gemeinsam abstimmen, wenn Postgres in der Cloud
   zum Engpass wird – vorher mit Postgres messen.
5. **Lasttest mit Postgres** (siehe oben) und einmal gegen eine Kopie in der Cloud, bevor die ganze Schule spielt.

## 5. Performance der App

Mit **Instruments** (Xcode → Product → Profile): *Time Profiler* für ruckelnde Karte/Animationen, *SwiftUI* für zu häufiges
Neuzeichnen, *Allocations/Leaks* für Speicher, *Network* für die Anfragen. Am echten iPhone messen, nicht im Simulator.
Verdächtig: die Karte mit vielen Spielern (Pins, Animationen, nearby alle 4 s) und die 3D-Figuren (SceneKit).
