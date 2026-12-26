package com.challengrapp.challengr.net

/** Gründe wie am Server (`QuizReport.Reason`). */
enum class QuizReportReason { FALSCHE_ANTWORT, UNKLAR, TIPPFEHLER, SONSTIGES }

object QuizApi {
    /** „Frage melden“, landet im Dashboard unter Quiz. */
    suspend fun report(questionId: Long, reason: QuizReportReason) {
        Api.post("api/quiz/questions/$questionId/report", """{"reason":"${reason.name}"}""")
    }
}
