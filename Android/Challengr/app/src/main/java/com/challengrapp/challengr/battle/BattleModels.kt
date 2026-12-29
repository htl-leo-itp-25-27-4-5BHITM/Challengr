package com.challengrapp.challengr.battle

import com.challengrapp.challengr.logic.BattleMode
import com.challengrapp.challengr.logic.BattleScreen
import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.PracticeBot
import com.challengrapp.challengr.logic.Sticker
import com.challengrapp.challengr.net.bool
import com.challengrapp.challengr.net.int
import com.challengrapp.challengr.net.long
import com.challengrapp.challengr.net.obj
import com.challengrapp.challengr.net.string
import kotlinx.serialization.json.JsonObject

/** Ein Battle aus `battle-requested` oder `battle-running`, aus Sicht des eigenen Spielers. */
data class BattleInfo(
    val id: Long,
    val opponentId: String,
    val opponentName: String,
    val opponentCharacter: GameCharacter,
    val ownCharacter: GameCharacter,
    /** Wir haben herausgefordert */
    val outgoing: Boolean,
    val mode: BattleMode,
    val category: String,
    val text: String,
    /** Nur Liga: noch freie gewertete Battles, dieses mitgezählt (0 = ohne Wertung) */
    val ratedLeft: Int? = null,
    val challengeId: Long? = null,
) {
    val screen get() = BattleScreen.forBattle(mode, category, text)
    val practice get() = opponentId == PracticeBot.ID

    companion object {
        /** `null`, wenn Felder fehlen oder das Battle uns nicht betrifft. */
        fun parse(json: JsonObject, ownId: String): BattleInfo? {
            val id = json.long("battleId") ?: return null
            val from = json.string("fromPlayerId") ?: return null
            val to = json.string("toPlayerId") ?: return null
            if (ownId != from && ownId != to) return null
            val outgoing = from == ownId
            val side = if (outgoing) "to" else "from"
            val ownSide = if (outgoing) "from" else "to"
            return BattleInfo(
                id = id,
                opponentId = if (outgoing) to else from,
                opponentName = json.string("${side}Name").orEmpty(),
                opponentCharacter = GameCharacter.from(json.string("${side}Character")),
                ownCharacter = GameCharacter.from(json.string("${ownSide}Character")),
                outgoing = outgoing,
                mode = BattleMode.from(json.string("mode")),
                category = json.string("challengeCategory").orEmpty(),
                text = json.string("challengeText").orEmpty(),
                ratedLeft = json.int("ratedLeft"),
                challengeId = json.long("challengeId"),
            )
        }
    }
}

enum class Outcome { WIN, LOSS, DRAW, CONFLICT }

/** `battle-result` aus Sicht des eigenen Spielers. */
data class BattleResult(
    val battleId: Long,
    val outcome: Outcome,
    val mode: BattleMode,
    val ownCharacter: GameCharacter,
    val opponentName: String,
    val opponentCharacter: GameCharacter,
    val trophyDelta: Int,
    /** `false` = Tageslimit erreicht; `null` = Friendly oder Übung */
    val rated: Boolean?,
    /** Messwert der Challenge, z. B. "reaction" → 312 zu 450 ms; "quiz" → Punkte; `null` ohne Messung oder bei gemessenem Unentschieden */
    val metric: Metric?,
    /** `null`, wenn im Friendly die Challenge nicht bekannt ist */
    val rematch: RematchTarget? = null,
    /** Übung gegen den Dummy, es geht um nichts */
    val practice: Boolean = false,
    /** Nur beim Sieger: Sticker aus dem Liga-Sieg */
    val sticker: Sticker? = null,
    /** Nur beim Sieger: neue Stufe der gespielten Figur */
    val levelUp: Int? = null,
    /** Geheime Figur eben freigeschaltet */
    val secret: GameCharacter? = null,
    /** Nur beim Sieger: Bonus-Trophäen fürs Kopfgeld */
    val bountyBonus: Int = 0,
) {
    data class Metric(val key: String, val own: Double, val opponent: Double)

    companion object {
        /** @param challengeId aus der Anfrage, das Ergebnis selbst nennt sie nicht */
        fun parse(json: JsonObject, ownId: String, challengeId: Long? = null): BattleResult? {
            val id = json.long("battleId") ?: return null
            val from = json.string("fromId") ?: return null
            val to = json.string("toId") ?: return null
            if (ownId != from && ownId != to) return null
            val own = if (from == ownId) "from" else "to"
            val opponent = if (from == ownId) "to" else "from"
            val winner = json.string("winnerId")
            val outcome = when {
                json.string("outcome") == "CONFLICT" -> Outcome.CONFLICT
                winner == null -> Outcome.DRAW
                winner == ownId -> Outcome.WIN
                else -> Outcome.LOSS
            }
            val won = outcome == Outcome.WIN
            val mode = BattleMode.from(json.string("mode"))
            return BattleResult(
                battleId = id,
                outcome = outcome,
                mode = mode,
                ownCharacter = GameCharacter.from(json.string("${own}Character")),
                opponentName = json.string("${opponent}Name").orEmpty(),
                opponentCharacter = GameCharacter.from(json.string("${opponent}Character")),
                trophyDelta = json.int(if (won) "winnerPointsDelta" else "loserPointsDelta") ?: 0,
                rated = json.bool("rated"),
                metric = json.obj("quiz")?.let { quiz ->
                    Metric("quiz", (quiz.int("${own}Score") ?: 0).toDouble(), (quiz.int("${opponent}Score") ?: 0).toDouble())
                } ?: metric(json, won),
                rematch = RematchTarget(if (from == ownId) to else from, mode, challengeId.takeIf { mode == BattleMode.FRIENDLY })
                    .takeIf { mode != BattleMode.FRIENDLY || challengeId != null },
                practice = PracticeBot.ID in setOf(from, to),
                sticker = Sticker.from(json.string("winnerSticker")).takeIf { won },
                levelUp = json.int("winnerLevelUp").takeIf { won },
                secret = GameCharacter.entries.firstOrNull { it.serverId == json.string("secretUnlocked") },
                bountyBonus = (json.int("bountyBonus") ?: 0).takeIf { won } ?: 0,
            )
        }

        private fun metric(json: JsonObject, won: Boolean): Metric? {
            val metrics = json.obj("metrics") ?: return null
            val key = metrics.keys.firstOrNull() ?: return null
            val values = metrics.obj(key) ?: return null
            val winner = values.string("winner")?.toDoubleOrNull() ?: return null
            val loser = values.string("loser")?.toDoubleOrNull() ?: return null
            return if (won) Metric(key, winner, loser) else Metric(key, loser, winner)
        }
    }
}
