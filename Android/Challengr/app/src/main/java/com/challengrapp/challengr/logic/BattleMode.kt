package com.challengrapp.challengr.logic

/** Spielmodus, gleiche Namen wie am Server (`BattleMode`). */
enum class BattleMode {
    FRIENDLY, FRIENDLY_QUIZ, RANKED_KNOWLEDGE, RANKED_REALLIFE;

    val isRanked get() = this == RANKED_KNOWLEDGE || this == RANKED_REALLIFE
    val isQuiz get() = this == RANKED_KNOWLEDGE || this == FRIENDLY_QUIZ

    companion object {
        /** Unbekannt oder fehlend → Friendly. */
        fun from(value: String?): BattleMode = entries.firstOrNull { it.name == value } ?: FRIENDLY
    }
}

/** Welcher Bildschirm zu welcher Challenge gehört, erkannt am deutschen Text (wie iOS `BattleScreen` und Server `MetricResults`). */
enum class BattleScreen {
    /** Quiz-Show: der Server schickt Fragen und Auflösung */
    QUIZ,
    REACTION,
    TIMING,
    SPRINT,
    COMPASS,
    COUNTRY,
    SHAKE,
    LOUDNESS,
    /** Ohne Messung: beide tippen „Geschafft“ */
    GENERIC,
    /** Geht auf diesem Handy nicht: nicht anbieten, Anfragen nur ablehnen */
    UNSUPPORTED;

    /** Das Handy misst; vorher kommt die Erklärung */
    val isMeasured get() = this != QUIZ && this != GENERIC && this != UNSUPPORTED

    companion object {
        fun forBattle(mode: BattleMode, category: String, text: String): BattleScreen = when {
            mode.isQuiz -> QUIZ
            // Alte Einzelfrage („Wissen“) gibt es im Friendly nicht mehr
            category == "Wissen" -> UNSUPPORTED
            category != "iPhone" -> GENERIC
            text.startsWith("Sprint-Challenge") -> SPRINT
            text.startsWith("Reaktions-Test") -> REACTION
            text.startsWith("Zeitgefühl") -> TIMING
            text.startsWith("Shake-Challenge") -> SHAKE
            text.startsWith("Schrei-Challenge") -> LOUDNESS
            // Liegestütz und Foto lost der Server für Android nicht aus
            !DeviceAbilities.hasCompass -> UNSUPPORTED
            text.startsWith("Länder-Kompass") -> COUNTRY
            text.startsWith("Kompass-Präzision") -> COMPASS
            else -> UNSUPPORTED
        }
    }
}
