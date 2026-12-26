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
    private val battles = BattleController("ich") { if (online) sent.add(it) else false }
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
        request(1, "mia", "ich", text = "Sprint-Challenge: Laufe")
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
        assertEquals(BattleScreen.UNSUPPORTED, screen("iPhone", "Länder-Kompass: Zeig"))
        assertEquals(BattleScreen.UNSUPPORTED, screen("Mutprobe", "Quiz-Show: 4 Fragen", BattleMode.FRIENDLY_QUIZ))
    }
}
