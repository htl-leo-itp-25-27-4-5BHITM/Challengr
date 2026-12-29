---
titel: Quiz-Show
stand: 2026-12-29 19:30
code:
  - Backend/challengrbackend/src/main/java/boundary/GameSocket.java
  - Backend/challengrbackend/src/main/java/control/QuizHistory.java
  - Backend/challengrbackend/src/main/resources/quiz-questions.txt
  - Swift/Challengr/Challengr/Logic/QuizShow.swift
  - Android/Challengr/app/src/main/java/com/challengrapp/challengr/battle/QuizShow.kt
quellen: [git log -- docs/regeln/quiz-show.md]
---

# Quiz-Show

Zwei Spieler beantworten nacheinander dieselben Wissensfragen; wer mehr Punkte hat, gewinnt. Der Server leitet alles, die App zeigt nur an.

## Regeln
- WENN ein Quiz-Battle angenommen wird (`isQuiz`: Liga Wissen oder Friendly-Quiz), DANN startet nach 3 s Intro Runde 1.
- Es gibt 4 Fragen, jede mit 4 Antworten und 15 s Zeit.
- Richtig = 100 Punkte + Tempo-Bonus bis 50: `100 + round(50 · (1 − Antwortzeit / 15 s))`. Falsch oder keine Antwort = 0.
- Nur die erste Antwort eines Spielers pro Runde zählt.
- WENN beide geantwortet haben, DANN endet die Runde sofort, sonst nach 15 s + 2 s Nachfrist.
- Nach jeder Runde 3,5 s Auflösung (richtige Antwort, was jeder gewählt hat, Punkte, Zwischenstand), dann die nächste Frage.
- WENN die letzte Runde aufgelöst ist, DANN gewinnt, wer mehr Gesamtpunkte hat. Gleichstand = Unentschieden (keine Trophäen).
- Der Gegner sieht nur, **dass** ich geantwortet habe, nicht was.
- WENN die App neu startet, DANN schickt der Server die aktuelle Frage mit der Restzeit nochmal, dazu die schon abgegebene eigene Antwort (`ownAnswer`) und ob der Gegner geantwortet hat (nie was). Live seit 29.12.; das iPhone braucht dafür den nächsten Build.
- Fragenauswahl: nur Fragen der Kategorie „Wissen“ mit richtiger Antwort. Die erste ist die Frage des Battles, der Rest wird ohne Wiederholung aufgefüllt. `QuizHistory` bevorzugt Fragen, die keiner der beiden zuletzt hatte (gemischt), danach die gesehenen.

## Zahlen
| Was | Wert |
|---|---|
| Fragen | 4 (Chaos „Mega-Quiz“: 6, zurzeit pausiert) |
| Zeit pro Frage | 15 s (+ 2 s Nachfrist) |
| Punkte richtig | 100 + 0…50 Tempo |
| Intro / Auflösung | 3 s / 3,5 s |
| Merkliste `QuizHistory` | letzte 100 Fragen pro Spieler, nur im Speicher (weg nach Neustart) |
| Anfrage gültig | 60 s; laufendes Battle 10 min |

## Sonderfälle
- **Liga** (`RANKED_KNOWLEDGE`): Sieger bekommt Trophäen, höchstens 3-mal pro Paar und Tag (siehe [Liga](liga-trophaeen.md)). **Friendly-Quiz** (`FRIENDLY_QUIZ`): gleicher Ablauf, null Trophäen/Coins. Die einzelne Wissensfrage gibt es nur noch als Friendly und nur in alten Apps/Backend-Pfaden.
- **Übung** gegen den Trainings-Dummy (`practice-bot`): nimmt nach 1,5 s an, antwortet zu 55 % richtig und nach 25–75 % der Rundenzeit (bekommt auch Tempo-Punkte). Zählt nirgends: keine Trophäen, Sticker, Aufgaben, Events, keine Fragen-Statistik.
- Geheime Figur Glitch: 3 fertig gespielte Übungs-Quiz-Shows in Folge mit 0 Punkten (Aufgeben zählt nicht).
- Chaos-Stunde „Mega-Quiz“: 6 statt 4 Fragen (Liga und Friendly); „Doppelte Trophäen“ verdoppelt den Sieger-Gewinn. Die Rundenzahl wird beim Start des Battles gelesen.
- Gibt es keine Frage im Pool, wird das Battle abgelehnt („Für diese Liga gibt es noch keine Challenges“).
- Die Fragen-Statistik („fast alle falsch“) zählt nur Battles zwischen echten Spielern.
- **Englische App** (WebSocket-URL mit `?lang=en`): Frage und Antworten kommen aus `quiz-questions-en.txt`, Antworten in derselben Reihenfolge wie auf Deutsch (Index und Auswertung gleich). Fehlt die Übersetzung oder wurde eine Antwort im Dashboard geändert, bleibt die Frage deutsch; eine im Dashboard umformulierte Frage wird über den ursprünglichen Text gefunden. Ältere Apps schicken kein `lang` → deutsch. Beide Spieler können verschiedene Sprachen haben.
- ⚠️ Abweichung: Die App kennt Rundenzahl und Zeit nur als Rückfallwerte (`rounds` = 4, `timeLimitSeconds` = 15); maßgeblich ist, was der Server schickt.

## Wo im Code
- Backend: `boundary/GameSocket.java` (ab Z. 1359: `startQuiz`, `startQuizRound`, `applyQuizAnswer`, `closeQuizRound`, `finishQuiz`, `quizPoints`), `boundary/BattleService.java` (`pickChallenge`, `quizQuestions`), `control/QuizHistory.java`, `control/PracticeBot.java` (`quizMove`), `control/GlitchSecret.java`
- App: `Logic/QuizShow.swift` (`QuizShowModel`), `Logic/BattleMode.swift` (`isQuiz`), Quiz-Studio-Ansicht `QuizStageView`
- Android: `battle/QuizShow.kt` (`QuizState`), `battle/QuizShowView.kt`
- Fragenkatalog: `resources/quiz-questions.txt`, `control/QuizQuestionSync.java`; Englisch: `resources/quiz-questions-en.txt` (deutsche Frage als Schlüssel), `control/QuizTranslations.java`, `GameSocket.englishApp`

## Hängt zusammen mit
[Liga/Trophäen](liga-trophaeen.md), [Chaos-Stunde](chaos-stunde.md), [Übungsmodus](../stolperfallen/features-testen.md), [Glitch](figuren-stufen.md), Fragen melden (Dashboard)
