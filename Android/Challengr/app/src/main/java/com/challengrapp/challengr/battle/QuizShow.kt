package com.challengrapp.challengr.battle

import com.challengrapp.challengr.net.bool
import com.challengrapp.challengr.net.int
import com.challengrapp.challengr.net.long
import com.challengrapp.challengr.net.obj
import com.challengrapp.challengr.net.string
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** `quiz-question`; die richtige Antwort verrät der Server erst in der Auflösung. */
data class QuizQuestion(
    val battleId: Long,
    val round: Int,
    val rounds: Int,
    val limitMs: Long,
    /** Restzeit beim Empfang (nach einem Neustart weniger als das Limit) */
    val remainingMs: Long,
    val id: Long,
    val text: String,
    val choices: List<String>,
    val scores: Map<String, Int>,
    /** Schon abgegebene Antwort, nur bei einer wiederholten Frage */
    val ownAnswer: Int? = null,
    val opponentAnswered: Boolean = false,
) {
    companion object {
        fun parse(json: JsonObject): QuizQuestion? {
            val question = json.obj("question") ?: return null
            val choices = (question["choices"] as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull ?: return null } ?: return null
            val limitMs = (json.int("timeLimitSeconds") ?: 15) * 1_000L
            return QuizQuestion(
                battleId = json.long("battleId") ?: return null,
                round = json.int("round") ?: return null,
                rounds = json.int("rounds") ?: 4,
                limitMs = limitMs,
                remainingMs = json.long("remainingMs") ?: limitMs,
                id = question.long("id") ?: 0,
                text = question.string("text") ?: return null,
                choices = choices,
                scores = scores(json),
                ownAnswer = json.int("ownAnswer")?.takeIf(choices.indices::contains),
                opponentAnswered = json.bool("opponentAnswered") == true,
            )
        }
    }
}

/** `quiz-round-result`: richtige Antwort, was jeder gewählt hat (-1 = nichts), Punkte. */
data class QuizRoundResult(
    val battleId: Long,
    val round: Int,
    val correctIndex: Int,
    val last: Boolean,
    val answers: Map<String, Answer>,
    val scores: Map<String, Int>,
) {
    data class Answer(val index: Int, val points: Int)

    companion object {
        fun parse(json: JsonObject): QuizRoundResult? {
            return QuizRoundResult(
                battleId = json.long("battleId") ?: return null,
                round = json.int("round") ?: return null,
                correctIndex = json.int("correctIndex") ?: -1,
                last = json.bool("last") == true,
                answers = json.obj("answers").orEmpty().mapValues { (_, value) ->
                    val answer = value as? JsonObject
                    Answer(answer?.int("answerIndex") ?: -1, answer?.int("points") ?: 0)
                },
                scores = scores(json),
            )
        }
    }
}

private fun scores(json: JsonObject): Map<String, Int> {
    val scores = json.obj("scores") ?: return emptyMap()
    return scores.keys.associateWith { scores.int(it) ?: 0 }
}

/**
 * Laufende Quiz-Show aus eigener Sicht (docs/wiki/systeme/quiz-show.md). Der Server leitet alles:
 * ohne Frage läuft das Intro, mit `reveal` die Auflösung, sonst die Frage.
 */
data class QuizState(
    val question: QuizQuestion? = null,
    /** Wann die Frage endet, auf der Uhr des `BattleController` */
    val deadline: Long = 0,
    val ownAnswer: Int? = null,
    val opponentAnswered: Boolean = false,
    val reveal: Reveal? = null,
    val ownScore: Int = 0,
    val opponentScore: Int = 0,
) {
    data class Reveal(val correctIndex: Int, val last: Boolean, val own: QuizRoundResult.Answer, val opponent: QuizRoundResult.Answer)

    fun remainingMs(now: Long): Long = if (question == null || reveal != null) 0 else (deadline - now).coerceAtLeast(0)

    fun canAnswer(now: Long) = ownAnswer == null && remainingMs(now) > 0

    /** Nach Verbindungsabbruch oder Neustart kommt dieselbe Frage nochmal: Die eigene Antwort bleibt stehen, es gilt die am Server. */
    fun asked(next: QuizQuestion, ownId: String, now: Long): QuizState {
        val base = if (question?.round == next.round) this else copy(ownAnswer = null, opponentAnswered = false)
        return base.copy(
            question = next, deadline = now + next.remainingMs, reveal = null,
            ownAnswer = next.ownAnswer ?: base.ownAnswer, opponentAnswered = next.opponentAnswered || base.opponentAnswered,
        ).scored(next.scores, ownId)
    }

    fun revealed(result: QuizRoundResult, ownId: String): QuizState {
        if (result.round != question?.round) return this
        val none = QuizRoundResult.Answer(-1, 0)
        val own = result.answers[ownId] ?: none
        val opponent = result.answers.entries.firstOrNull { it.key != ownId }?.value ?: none
        return copy(reveal = Reveal(result.correctIndex, result.last, own, opponent)).scored(result.scores, ownId)
    }

    private fun scored(scores: Map<String, Int>, ownId: String) = copy(
        ownScore = scores[ownId] ?: ownScore,
        opponentScore = scores.entries.firstOrNull { it.key != ownId }?.value ?: opponentScore,
    )
}
