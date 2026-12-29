package com.challengrapp.challengr.battle

import com.challengrapp.challengr.logic.BattleMode
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.sound.SoundEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BattleSoundsTest {
    private val sounds = BattleSounds()
    private val empty = BattleState()
    private fun battle(id: Long, outgoing: Boolean) = BattleInfo(
        id, "mia", "Mia", GameCharacter.LYRA, GameCharacter.KAI, outgoing, BattleMode.FRIENDLY, "Mutprobe", "Wer traut sich",
    )
    private fun result(id: Long, outcome: Outcome) = BattleResult(
        id, outcome, BattleMode.FRIENDLY, GameCharacter.KAI, "Mia", GameCharacter.LYRA, 0, null, null,
    )

    @Test
    fun `Anfrage, Start und Ergebnis klingen je einmal`() {
        val asked = BattleState(incoming = battle(1, outgoing = false))
        assertEquals(SoundEffect.CHALLENGE_INCOMING, sounds.next(empty, asked))
        assertNull(sounds.next(asked, asked.copy(answering = true)))
        // Neu verbunden: dieselbe Anfrage kommt nochmal
        assertNull(sounds.next(empty, asked))
        val running = BattleState(running = battle(1, outgoing = false))
        assertEquals(SoundEffect.BATTLE_START, sounds.next(asked, running))
        assertEquals(SoundEffect.WIN, sounds.next(running, BattleState(result = result(1, Outcome.WIN))))
        assertEquals(SoundEffect.LOSE, sounds.next(running, BattleState(result = result(2, Outcome.DRAW))))
    }

    @Test
    fun `Eigene Anfrage, angenommen oder abgelehnt`() {
        val sent = BattleState(outgoing = battle(1, outgoing = true))
        assertEquals(SoundEffect.CHALLENGE_SENT, sounds.next(empty, sent))
        assertEquals(SoundEffect.CHALLENGE_ACCEPTED, sounds.next(sent, BattleState(running = battle(1, outgoing = true))))
        assertEquals(SoundEffect.CHALLENGE_CLOSED, sounds.next(sent, BattleState(notice = 1 to Notice.Declined)))
        assertEquals(SoundEffect.CHALLENGE_CLOSED, sounds.next(sent, BattleState(rematchNotice = RematchNotice(Notice.Declined, false))))
        assertNull(sounds.next(sent, BattleState(notice = 2 to Notice.NoAnswer)))
    }

    @Test
    fun `Nach einem Neustart im schon abgegebenen Battle bleibt es still`() {
        assertNull(sounds.next(empty, BattleState(running = battle(1, outgoing = true), submitted = true)))
    }
}
