package com.challengrapp.challengr.logic

/** Aura unter der Figur nach ihrer Stufe (1–10): Bronze ab 3, Silber ab 6, Gold mit 10 (wie iOS `CharacterLevel.tier`). */
enum class CharacterTier(val color: Long) {
    BRONZE(0xFFD98540),
    SILVER(0xFFC7DBF2),
    GOLD(0xFFFFD133);

    companion object {
        fun of(level: Int): CharacterTier? = when {
            level >= 10 -> GOLD
            level >= 6 -> SILVER
            level >= 3 -> BRONZE
            else -> null
        }
    }
}
