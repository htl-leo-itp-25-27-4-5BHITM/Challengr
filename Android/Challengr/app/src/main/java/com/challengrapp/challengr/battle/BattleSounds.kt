package com.challengrapp.challengr.battle

import com.challengrapp.challengr.sound.SoundEffect

/** Welcher Ton zu einer Änderung im Ablauf gehört. Merkt sich, was schon zu hören war: Nach dem Neuverbinden kommt alles nochmal. */
class BattleSounds {
    private val heard = mutableSetOf<String>()

    fun next(before: BattleState, after: BattleState): SoundEffect? {
        val running = after.running
        val result = after.result
        val incoming = after.incoming
        val outgoing = after.outgoing
        return when {
            // Schon abgegeben heißt: App neu gestartet, das Battle hat nicht gerade erst begonnen
            running != null && running.id != before.running?.id && !after.submitted && first("start", running.id) ->
                if (running.outgoing) SoundEffect.CHALLENGE_ACCEPTED else SoundEffect.BATTLE_START
            result != null && result.battleId != before.result?.battleId && first("result", result.battleId) ->
                if (result.outcome == Outcome.WIN) SoundEffect.WIN else SoundEffect.LOSE
            incoming != null && incoming.id != before.incoming?.id && first("request", incoming.id) -> SoundEffect.CHALLENGE_INCOMING
            outgoing != null && outgoing.id != before.outgoing?.id && first("request", outgoing.id) -> SoundEffect.CHALLENGE_SENT
            after.notice != null && after.notice.first != before.notice?.first && after.notice.second.isRefusal -> SoundEffect.CHALLENGE_CLOSED
            after.rematchNotice != null && after.rematchNotice != before.rematchNotice && after.rematchNotice.notice.isRefusal -> SoundEffect.CHALLENGE_CLOSED
            else -> null
        }
    }

    private fun first(what: String, id: Long) = heard.add("$what-$id")

    private val Notice.isRefusal get() = this == Notice.Declined || this == Notice.Withdrawn || this is Notice.Rejected
}
