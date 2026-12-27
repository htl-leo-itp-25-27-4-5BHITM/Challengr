package com.challengrapp.challengr.battle

import com.challengrapp.challengr.logic.BattleMode
import com.challengrapp.challengr.logic.BattleScreen
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.net.string
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BattleControllerTest {
    private val sent = mutableListOf<JsonObject>()
    private var online = true
    private var now = 0L
    private val battles = BattleController("ich", { now }) { if (online) sent.add(it) else false }
    private val state get() = battles.state.value
    private val notice get() = state.notice?.second

    private fun receive(json: String) = battles.onMessage(Json.parseToJsonElement(json).jsonObject)

    private fun request(id: Int, from: String, to: String, type: String = "battle-requested", extra: String = "", text: String = "Reaktions-Test: Tippe") = receive(
        """{"type":"$type","battleId":$id,"fromPlayerId":"$from","toPlayerId":"$to","challengeId":254,"challengeText":"$text",
           "challengeCategory":"iPhone","fromName":"$from","toName":"$to","fromCharacter":"lyra","toCharacter":null,"mode":"FRIENDLY"$extra}"""
    )
    private fun status(id: Int, status: String) = receive("""{"type":"battle-updated","battleId":$id,"status":"$status"}""")

    @Test
    fun `Annehmen startet das Battle erst mit der Bestaetigung vom Server`() {
        request(1, "mia", "ich")
        assertEquals("mia", state.incoming?.opponentName)
        assertEquals(GameCharacter.LYRA, state.incoming?.opponentCharacter)
        battles.accept()
        battles.accept() // Doppeltipp
        assertEquals(listOf("ACCEPTED"), sent.map { it.string("status") })
        assertTrue(state.answering)
        assertNull(state.running)
        status(1, "ACCEPTED")
        assertEquals(1L, state.running?.id)
        assertNull(state.incoming)
    }

    @Test
    fun `Zu spaet angenommen zeigt abgelaufen statt eines Battles`() {
        request(1, "mia", "ich")
        battles.accept()
        status(1, "EXPIRED")
        assertNull(state.running)
        assertNull(state.incoming)
        assertFalse(state.answering)
        assertEquals(Notice.Expired, notice)
    }

    @Test
    fun `Eigene Anfrage wird abgelehnt, laeuft ab oder startet`() {
        request(1, "ich", "mia"); status(1, "DECLINED")
        assertNull(state.outgoing)
        assertEquals(Notice.Declined, notice)
        request(2, "ich", "mia"); status(2, "EXPIRED")
        assertEquals(Notice.NoAnswer, notice)
        request(3, "ich", "mia"); status(3, "ACCEPTED")
        assertEquals(3L, state.running?.id)
    }

    @Test
    fun `Fremde Battles und unbekannte IDs aendern nichts`() {
        request(1, "mia", "tom")
        status(9, "ACCEPTED")
        assertEquals(BattleState(), state)
    }

    @Test
    fun `Waehrend eines Battles werden neue Anfragen abgelehnt`() {
        request(1, "ich", "mia"); status(1, "ACCEPTED")
        request(2, "tom", "ich")
        assertNull(state.incoming)
        assertEquals("DECLINED", sent.last().string("status"))
        assertEquals(Notice.AutoDeclined("tom"), notice)
    }

    @Test
    fun `Was es auf Android nicht gibt, laesst sich nicht annehmen, aber ablehnen`() {
        request(1, "mia", "ich", text = "Schrei-Challenge: Sei")
        assertEquals(BattleScreen.UNSUPPORTED, state.incoming?.screen)
        battles.accept()
        assertTrue(sent.isEmpty())
        battles.decline()
        assertEquals("DECLINED", sent.single().string("status"))
    }

    @Test
    fun `Messwert geht genau einmal raus und wartet ohne Verbindung`() {
        request(1, "ich", "mia"); status(1, "ACCEPTED")
        online = false
        assertFalse(battles.submitMetric("reaction-result", "ms", 300.0))
        assertFalse(state.submitted)
        online = true
        assertTrue(battles.submitMetric("reaction-result", "ms", 300.0))
        assertTrue(battles.submitMetric("reaction-result", "ms", 1.0))
        assertEquals("300.0", sent.single().string("ms"))
    }

    @Test
    fun `Nach dem Neuverbinden verschwinden alte Anfragen, ein bestaetigtes Battle bleibt`() {
        request(1, "ich", "mia"); status(1, "ACCEPTED")
        request(2, "ich", "tom")
        receive("""{"type":"socket-opened"}""")
        assertNull(state.outgoing)
        request(1, "ich", "mia", type = "battle-running", extra = ""","submitted":true""")
        battles.dropUnconfirmed()
        assertEquals(1L, state.running?.id)
        assertTrue(state.submitted)
        // Beim naechsten Mal meldet der Server es nicht mehr
        receive("""{"type":"socket-opened"}""")
        battles.dropUnconfirmed()
        assertNull(state.running)
        assertEquals(Notice.EndedWhileOffline, notice)
    }

    @Test
    fun `Ergebnis aus eigener Sicht`() {
        request(1, "ich", "mia"); status(1, "ACCEPTED")
        receive(
            """{"type":"battle-result","battleId":1,"outcome":"WIN","mode":"FRIENDLY","winnerId":"mia","winnerPointsDelta":0,"loserId":"ich",
               "loserPointsDelta":0,"fromId":"ich","fromName":"ich","fromCharacter":"kai","toId":"mia","toName":"mia","toCharacter":null,
               "metrics":{"reaction":{"winner":280,"loser":410}}}"""
        )
        assertNull(state.running)
        val result = state.result!!
        assertEquals(Outcome.LOSS, result.outcome)
        assertEquals(GameCharacter.KAI, result.ownCharacter)
        assertEquals(BattleResult.Metric("reaction", own = 410.0, opponent = 280.0), result.metric)
        battles.closeResult()
        assertNull(state.result)
    }

    @Test
    fun `Unentschieden hat keinen Sieger`() {
        receive("""{"type":"battle-result","battleId":1,"outcome":"DRAW","mode":"FRIENDLY","winnerId":null,"loserId":null,"fromId":"ich","toId":"mia"}""")
        assertEquals(Outcome.DRAW, state.result?.outcome)
        assertNull(state.result?.metric)
    }

    @Test
    fun `Welcher Bildschirm zu welcher Challenge gehoert`() {
        fun screen(category: String, text: String, mode: BattleMode = BattleMode.FRIENDLY) = BattleScreen.forBattle(mode, category, text)
        assertEquals(BattleScreen.TIMING, screen("iPhone", "Zeitgefühl: Stoppe genau"))
        assertEquals(BattleScreen.REACTION, screen("iPhone", "Reaktions-Test: Tippe", BattleMode.RANKED_REALLIFE))
        assertEquals(BattleScreen.GENERIC, screen("Mutprobe", "Wer traut sich"))
        assertEquals(BattleScreen.COUNTRY, screen("iPhone", "Länder-Kompass: Zeig"))
        assertEquals(BattleScreen.COMPASS, screen("iPhone", "Kompass-Präzision: Richte", BattleMode.RANKED_REALLIFE))
        assertEquals(BattleScreen.SPRINT, screen("iPhone", "Sprint-Challenge: Laufe"))
        assertEquals(BattleScreen.SHAKE, screen("iPhone", "Shake-Challenge: Schüttle"))
        assertEquals(BattleScreen.UNSUPPORTED, screen("iPhone", "Liegestütz-Zähler: Zähle"))
        assertEquals(BattleScreen.QUIZ, screen("Mutprobe", "Quiz-Show: 4 Fragen", BattleMode.FRIENDLY_QUIZ))
        assertEquals(BattleScreen.QUIZ, screen("Wissen", "Quiz-Show: 6 Fragen", BattleMode.RANKED_KNOWLEDGE))
        assertEquals(BattleScreen.UNSUPPORTED, screen("Wissen", "Alte Einzelfrage"))
    }

    private fun startQuiz() {
        request(1, "ich", "mia"); status(1, "ACCEPTED")
    }
    private fun question(round: Int, remainingMs: Int = 15_000, battle: Int = 1, own: Int = 0, opponent: Int = 0) = receive(
        """{"type":"quiz-question","battleId":$battle,"round":$round,"rounds":4,"timeLimitSeconds":15,"remainingMs":$remainingMs,
           "question":{"id":70,"text":"Frage $round","choices":["a","b","c","d"]},"scores":{"mia":$opponent,"ich":$own}}"""
    )
    private fun reveal(round: Int, ownIndex: Int, last: Boolean = false) = receive(
        """{"type":"quiz-round-result","battleId":1,"round":$round,"rounds":4,"correctIndex":2,"last":$last,
           "answers":{"mia":{"answerIndex":1,"points":0},"ich":{"answerIndex":$ownIndex,"points":140}},"scores":{"mia":0,"ich":140}}"""
    )

    @Test
    fun `Quiz-Frage laeuft ab, nur die erste Antwort geht raus`() {
        startQuiz()
        assertNull(state.quiz.question)
        now = 1_000
        question(1)
        assertEquals(listOf("a", "b", "c", "d"), state.quiz.question?.choices)
        assertEquals(15_000L, state.quiz.remainingMs(now))
        now = 5_000
        assertEquals(11_000L, state.quiz.remainingMs(now))
        battles.answerQuiz(2)
        battles.answerQuiz(3)
        assertEquals("""{"type":"quiz-answer","battleId":1,"round":1,"answerIndex":2}""", sent.single().toString())
        assertEquals(2, state.quiz.ownAnswer)
    }

    @Test
    fun `Nach Ablauf der Zeit geht keine Quiz-Antwort mehr`() {
        startQuiz(); question(1)
        now = 15_000
        battles.answerQuiz(0)
        assertTrue(sent.isEmpty())
        assertNull(state.quiz.ownAnswer)
    }

    @Test
    fun `Ohne Verbindung bleibt die Quiz-Antwort offen`() {
        startQuiz(); question(1)
        online = false
        battles.answerQuiz(0)
        assertNull(state.quiz.ownAnswer)
        assertEquals(Notice.Offline, notice)
    }

    @Test
    fun `Aufloesung zeigt Antworten und Punkte, die naechste Frage raeumt auf`() {
        startQuiz(); question(1)
        battles.answerQuiz(2)
        receive("""{"type":"quiz-opponent-answered","battleId":1,"round":1}""")
        assertTrue(state.quiz.opponentAnswered)
        reveal(1, ownIndex = 2)
        assertEquals(QuizState.Reveal(2, false, QuizRoundResult.Answer(2, 140), QuizRoundResult.Answer(1, 0)), state.quiz.reveal)
        assertEquals(140, state.quiz.ownScore)
        assertEquals(0, state.quiz.opponentScore)
        battles.answerQuiz(1)
        assertEquals(1, sent.size)
        question(2, own = 140)
        assertNull(state.quiz.reveal)
        assertNull(state.quiz.ownAnswer)
        assertFalse(state.quiz.opponentAnswered)
        assertEquals(140, state.quiz.ownScore)
    }

    @Test
    fun `Quiz nach Verbindungsabbruch schickt die Antwort nochmal, nach Neustart gilt die Restzeit`() {
        startQuiz(); question(1)
        battles.answerQuiz(3)
        receive("""{"type":"socket-opened"}""")
        request(1, "ich", "mia", type = "battle-running", extra = ""","submitted":false""")
        question(1, remainingMs = 4_000)
        assertEquals(3, state.quiz.ownAnswer)
        assertEquals(2, sent.size)
        assertEquals(sent[0], sent[1])
        assertEquals(4_000L, state.quiz.remainingMs(now))
    }

    @Test
    fun `Fremde und veraltete Quiz-Nachrichten aendern nichts`() {
        startQuiz(); question(2)
        val before = state
        question(1, battle = 9)
        reveal(1, ownIndex = 0)
        receive("""{"type":"quiz-opponent-answered","battleId":1,"round":1}""")
        assertEquals(before, state)
    }

    @Test
    fun `Neues Quiz faengt leer an, Endstand steht im Ergebnis`() {
        startQuiz(); question(1); reveal(1, ownIndex = 2)
        receive(
            """{"type":"battle-result","battleId":1,"outcome":"DRAW","mode":"RANKED_KNOWLEDGE","winnerId":null,"fromId":"mia","toId":"ich",
               "quiz":{"fromScore":230,"toScore":230}}"""
        )
        assertEquals(BattleResult.Metric("quiz", own = 230.0, opponent = 230.0), state.result?.metric)
        request(2, "ich", "mia"); status(2, "ACCEPTED")
        assertEquals(QuizState(), state.quiz)
    }
}
