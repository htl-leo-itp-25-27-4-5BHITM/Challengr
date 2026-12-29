package com.challengrapp.challengr.battle

import com.challengrapp.challengr.logic.GameCharacter
import com.challengrapp.challengr.logic.PracticeBot
import com.challengrapp.challengr.net.NemesisDto
import com.challengrapp.challengr.logic.BattleMode
import com.challengrapp.challengr.logic.BattleScreen
import com.challengrapp.challengr.net.GameSocket
import com.challengrapp.challengr.net.bool
import com.challengrapp.challengr.net.int
import com.challengrapp.challengr.net.long
import com.challengrapp.challengr.net.string
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Kurze Meldung oben auf der Karte. */
sealed interface Notice {
    data object Declined : Notice
    data object Withdrawn : Notice
    data object Expired : Notice
    data object NoAnswer : Notice
    data object Abandoned : Notice
    /** Nach einem Verbindungsabbruch kennt der Server das Battle nicht mehr als laufend */
    data object EndedWhileOffline : Notice
    data object Offline : Notice
    /** Das Konto ist auf einem anderen Handy offen */
    data object OtherDevice : Notice
    /** Der Spieler hat gerade jemanden blockiert */
    data object Blocked : Notice
    /** Man steht im Umkreis eines Hotspots und war heute noch nicht da */
    data class HotspotNear(val name: String) : Notice
    data class CheckedIn(val name: String, val coins: Int) : Notice
    /** HTTP-Status vom Server, 0 ohne Verbindung */
    data class CheckinFailed(val code: Int) : Notice
    /** Der Erzfeind ist gerade in den Umkreis gekommen */
    data class NemesisNear(val nemesis: NemesisDto) : Notice
    /** Text aus dem Dashboard, für alle gleich */
    data class Announcement(val text: String) : Notice
    data class Unlocked(val character: GameCharacter) : Notice
    data class FriendAsked(val name: String) : Notice
    data object FriendAskFailed : Notice
    data class AutoDeclined(val name: String) : Notice
    /** Grund vom Server, deutscher Text */
    data class Rejected(val reason: String) : Notice
}

data class BattleState(
    val incoming: BattleInfo? = null,
    /** Antwort ist unterwegs: Knöpfe sperren, bis der Server bestätigt */
    val answering: Boolean = false,
    val outgoing: BattleInfo? = null,
    val running: BattleInfo? = null,
    /** Eigenes Ergebnis ist abgegeben, es fehlt nur noch der Gegner */
    val submitted: Boolean = false,
    val opponentFinished: Boolean = false,
    /** Nur bei `BattleScreen.QUIZ` */
    val quiz: QuizState = QuizState(),
    val result: BattleResult? = null,
    /** Revanche abgeschickt, der Server hat noch nicht geantwortet */
    val rematchSent: Boolean = false,
    val rematchNotice: RematchNotice? = null,
    /** Nummer dabei, damit dieselbe Meldung zweimal hintereinander wieder erscheint */
    val notice: Pair<Int, Notice>? = null,
)

/**
 * Ablauf vom Herausfordern bis zum Ergebnis. Der Server entscheidet (docs/wiki/systeme/battle-ablauf.md):
 * Ein Battle beginnt erst mit `battle-updated ACCEPTED`, nicht schon beim Tippen auf „Annehmen“.
 * Alle Aufrufe auf dem Main-Thread. `send` liefert `false` ohne Verbindung.
 */
class BattleController(
    val ownId: String,
    /** Name des Übungsgegners in der Sprache der App */
    private val practiceName: String = PracticeBot.SERVER_NAME,
    /** Fortlaufende Uhr in ms für den Countdown der Quiz-Show */
    val now: () -> Long,
    private val send: (JsonObject) -> Boolean,
) {
    private val _state = MutableStateFlow(BattleState())
    val state: StateFlow<BattleState> = _state

    private var noticeCount = 0
    /** Seit dem Neuverbinden noch nicht vom Server als laufend bestätigt */
    private var unconfirmed: Long? = null
    private var lastResultId: Long? = null
    /** Letzte Abgabe (Battle, Nachricht): Riss die Verbindung dabei ab, geht sie nach dem Neuverbinden nochmal raus */
    private var submission: Pair<Long, JsonObject>? = null
    /** Beide wollten gleichzeitig Revanche: Die Absage für die eigene Anfrage kommt noch und ist egal */
    private var ignoreRejection = false

    fun onMessage(json: JsonObject) {
        when (json.string("type")) {
            GameSocket.OPENED_TYPE -> onReconnected()
            "battle-requested" -> battle(json)?.let(::onRequested)
            "battle-running" -> battle(json)?.let { onRunning(it, json.bool("submitted") == true) }
            "battle-updated" -> onUpdated(json.long("battleId") ?: return, json.string("status").orEmpty())
            "battle-pending" -> ifRunning(json) { it.copy(submitted = true) }
            "opponent-finished" -> ifRunning(json) { it.copy(opponentFinished = true) }
            "quiz-question" -> QuizQuestion.parse(json)?.let(::onQuestion)
            "quiz-round-result" -> QuizRoundResult.parse(json)?.let { result ->
                ifRunning(json) { it.copy(quiz = it.quiz.revealed(result, ownId)) }
            }
            "quiz-opponent-answered" -> ifRunning(json) {
                if (json.int("round") == it.quiz.question?.round) it.copy(quiz = it.quiz.copy(opponentAnswered = true)) else it
            }
            "battle-rejected" -> onRejected(Notice.Rejected(json.string("reason").orEmpty()))
            "battle-result" -> onResult(json)
        }
    }

    // Aktionen

    private fun battle(json: JsonObject) =
        BattleInfo.parse(json, ownId)?.let { if (it.practice) it.copy(opponentName = practiceName) else it }

    fun challenge(toId: String, mode: BattleMode, challengeId: Long?) {
        if (!sendChallenge(toId, mode, challengeId)) notify(Notice.Offline)
    }

    private fun sendChallenge(toId: String, mode: BattleMode, challengeId: Long?): Boolean {
        ignoreRejection = false
        return send(buildJsonObject {
            put("type", "create-battle")
            put("fromId", ownId)
            put("toId", toId)
            put("mode", mode.name)
            challengeId?.let { put("challengeId", it) }
        })
    }

    /** Aus dem Ergebnis heraus: Für den Server eine ganz normale Anfrage. */
    fun requestRematch() {
        val now = _state.value
        val target = now.result?.rematch ?: return
        if (now.rematchSent || now.outgoing != null) return
        val sent = sendChallenge(target.opponentId, target.mode, target.challengeId)
        _state.update {
            if (sent) it.copy(rematchSent = true, rematchNotice = null)
            else it.copy(rematchNotice = RematchNotice(Notice.Offline, canRetry = true))
        }
    }

    /** Der Server hat auf die Revanche nicht geantwortet, vermutlich ist die Verbindung weg. */
    fun rematchTimedOut() = _state.update {
        if (it.rematchSent) it.copy(rematchSent = false, rematchNotice = RematchNotice(Notice.Offline, canRetry = true)) else it
    }

    fun accept() = answer("ACCEPTED")
    fun decline() = answer("DECLINED")

    private fun answer(status: String) {
        val battle = _state.value.incoming ?: return
        if (_state.value.answering) return
        // Was es hier noch nicht gibt, könnte man nur verlieren
        if (status == "ACCEPTED" && battle.screen == BattleScreen.UNSUPPORTED) return
        if (sendStatus(battle.id, status)) _state.update { it.copy(answering = true) }
    }

    fun cancel() {
        _state.value.outgoing?.let { sendStatus(it.id, "CANCELLED") }
    }

    fun surrender() {
        _state.value.running?.let { sendStatus(it.id, "DONE_SURRENDER") }
    }

    /** Antwort in der Quiz-Show; nur die erste pro Frage zählt. */
    fun answerQuiz(index: Int) {
        val quiz = _state.value.quiz
        val question = quiz.question ?: return
        if (_state.value.running?.id != question.battleId || !quiz.canAnswer(now())) return
        if (sendAnswer(question, index)) _state.update { it.copy(quiz = it.quiz.copy(ownAnswer = index)) }
        else notify(Notice.Offline)
    }

    private fun sendAnswer(question: QuizQuestion, index: Int) = send(buildJsonObject {
        put("type", "quiz-answer")
        put("battleId", question.battleId)
        put("round", question.round)
        put("answerIndex", index)
    })

    /** Friendly ohne Messung: „Geschafft“ */
    fun finished() = submit("friendly-finished") {}

    /** Messwert abgeben, z. B. `reaction-result` in ms. Der erste Wert zählt. */
    fun submitMetric(type: String, field: String, value: Double) = submit(type) { put(field, value) }

    /** `false`, wenn gerade keine Verbindung besteht; der Bildschirm versucht es dann erneut. */
    private fun submit(type: String, fields: JsonObjectBuilder.() -> Unit): Boolean {
        val battle = _state.value.running ?: return true
        if (_state.value.submitted) return true
        val message = buildJsonObject { put("type", type); put("battleId", battle.id); fields() }
        val sent = send(message)
        if (sent) {
            submission = battle.id to message
            _state.update { it.copy(submitted = true) }
        }
        return sent
    }

    /** Eine offene Revanche läuft auf der Karte weiter. */
    fun closeResult() = _state.update { it.copy(result = null, rematchSent = false, rematchNotice = null) }

    fun noticeShown(number: Int) = _state.update { if (it.notice?.first == number) it.copy(notice = null) else it }

    /** Ein paar Sekunden nach dem Neuverbinden: Was der Server nicht als laufend gemeldet hat, ist vorbei. */
    fun dropUnconfirmed() {
        val id = unconfirmed ?: return
        unconfirmed = null
        if (_state.value.running?.id != id) return
        _state.update { it.copy(running = null) }
        notify(Notice.EndedWhileOffline)
    }

    // Nachrichten

    private fun onReconnected() {
        // Offene Anfragen kommen gleich neu; geschlossene hätten wir verpasst
        _state.update { it.copy(incoming = null, outgoing = null, answering = false) }
        unconfirmed = _state.value.running?.id
    }

    private fun onRequested(battle: BattleInfo) {
        val now = _state.value
        when {
            battle.outgoing -> _state.update { it.copy(outgoing = battle, rematchSent = false) }
            // Gleich nach dem Neuverbinden ist offen, ob das alte Battle noch läuft: erst `onRunning` lehnt ab
            now.running != null && now.running.id == unconfirmed -> _state.update { it.copy(incoming = battle) }
            now.running != null -> {
                autoDecline(battle)
            }
            else -> {
                val crossed = now.rematchSent && now.result?.rematch?.matches(battle) == true
                _state.update { it.copy(incoming = battle, answering = it.answering && it.incoming?.id == battle.id) }
                if (crossed) {
                    _state.update { it.copy(rematchSent = false) }
                    ignoreRejection = true
                    accept()
                }
            }
        }
    }

    private fun autoDecline(battle: BattleInfo) {
        sendStatus(battle.id, "DECLINED")
        notify(Notice.AutoDeclined(battle.opponentName))
    }

    private fun onRejected(notice: Notice) {
        when {
            ignoreRejection -> ignoreRejection = false
            _state.value.rematchSent -> _state.update { it.copy(rematchSent = false, rematchNotice = RematchNotice(notice, canRetry = true)) }
            else -> notify(notice)
        }
    }

    private fun onResult(json: JsonObject) {
        val challengeId = _state.value.running?.takeIf { it.id == json.long("battleId") }?.challengeId
        val result = BattleResult.parse(json, ownId, challengeId)?.let { if (it.practice) it.copy(opponentName = practiceName) else it } ?: return
        send(buildJsonObject { put("type", "result-received"); put("battleId", result.battleId) })
        // Nach einem Verbindungsabbruch liefert der Server das Ergebnis eventuell noch einmal
        if (result.battleId == lastResultId) return
        lastResultId = result.battleId
        _state.update {
            it.copy(running = it.running?.takeIf { b -> b.id != result.battleId }, result = result, rematchSent = false, rematchNotice = null)
        }
    }

    /** Absage zur Revanche im Ergebnis zeigen, sonst als Meldung oben. */
    private fun closed(battle: BattleInfo, notice: Notice, canRetry: Boolean = true) {
        if (_state.value.result?.rematch?.opponentId == battle.opponentId) {
            _state.update { it.copy(rematchNotice = RematchNotice(notice, canRetry)) }
        } else notify(notice)
    }

    private fun onRunning(battle: BattleInfo, submitted: Boolean) {
        if (unconfirmed == battle.id) unconfirmed = null
        if (_state.value.running?.id != battle.id) {
            start(battle)
            _state.update { it.copy(submitted = submitted) }
            return
        }
        // Kurzer Abbruch mitten im Battle: der Bildschirm bleibt, wie er ist
        val lost = submission?.takeIf { it.first == battle.id && !submitted }
        _state.update { it.copy(submitted = submitted || lost != null && send(lost.second)) }
        _state.value.incoming?.let {
            _state.update { s -> s.copy(incoming = null) }
            autoDecline(it)
        }
    }

    private fun onQuestion(question: QuizQuestion) {
        if (_state.value.running?.id != question.battleId) return
        _state.update { it.copy(quiz = it.quiz.asked(question, ownId, now())) }
        if (question.ownAnswer != null) return // schon am Server
        // Dieselbe Frage nochmal heißt: Verbindung war weg. Die Antwort kann verloren sein, doppelt zählt sie nicht.
        _state.value.quiz.ownAnswer?.let { sendAnswer(question, it) }
    }

    private fun onUpdated(id: Long, status: String) {
        val now = _state.value
        val incoming = now.incoming?.takeIf { it.id == id }
        val outgoing = now.outgoing?.takeIf { it.id == id }
        when (status) {
            "ACCEPTED" -> (incoming ?: outgoing)?.let(::start)
            "DECLINED", "CANCELLED", "EXPIRED" -> {
                if (incoming == null && outgoing == null) return
                _state.update {
                    it.copy(
                        incoming = it.incoming.takeIf { incoming == null },
                        answering = it.answering && incoming == null,
                        outgoing = it.outgoing.takeIf { outgoing == null },
                    )
                }
                when {
                    incoming != null && status == "CANCELLED" -> closed(incoming, Notice.Withdrawn)
                    incoming != null && status == "EXPIRED" -> closed(incoming, Notice.Expired)
                    outgoing != null && status == "DECLINED" -> closed(outgoing, Notice.Declined, canRetry = false)
                    outgoing != null && status == "EXPIRED" -> closed(outgoing, Notice.NoAnswer)
                }
            }
            "ABANDONED" -> if (now.running?.id == id) {
                _state.update { it.copy(running = null) }
                notify(Notice.Abandoned)
            }
        }
    }

    private fun start(battle: BattleInfo) {
        // Eigene Anfrage an jemand anderen zurückziehen, sonst reißt deren Annahme einen aus diesem Battle
        _state.value.outgoing?.takeIf { it.id != battle.id }?.let { sendStatus(it.id, "CANCELLED") }
        _state.update { it.started(battle) }
    }

    private fun BattleState.started(battle: BattleInfo) = copy(
        incoming = incoming?.takeIf { it.id != battle.id },
        outgoing = null,
        answering = false,
        running = battle,
        submitted = false,
        opponentFinished = false,
        quiz = QuizState(),
        result = null,
        rematchSent = false,
        rematchNotice = null,
    )

    private fun ifRunning(json: JsonObject, change: (BattleState) -> BattleState) {
        val id = json.long("battleId")
        _state.update { if (it.running != null && it.running.id == id) change(it) else it }
    }

    private fun sendStatus(id: Long, status: String): Boolean {
        val sent = send(buildJsonObject {
            put("type", "update-battle-status")
            put("battleId", id)
            put("status", status)
        })
        if (!sent) notify(Notice.Offline)
        return sent
    }

    fun notify(notice: Notice) = _state.update { it.copy(notice = ++noticeCount to notice) }
}
