package com.challengrapp.challengr.logic

import com.challengrapp.challengr.R

/** Spielfiguren mit Server-ID und Karten-Animation (wie iOS `GameCharacter`). */
enum class GameCharacter(val serverId: String, val mapSheet: Int) {
    JUNGE("junge", R.drawable.mapsheet_junge),
    MAEDCHEN("maedchen", R.drawable.mapsheet_maedchen),
    SIR_BRECHT("sir-brecht", R.drawable.mapsheet_sirbrecht),
    RAGNAR("ragnar", R.drawable.mapsheet_ragnar),
    HAYATO("hayato", R.drawable.mapsheet_hayato),
    KAGE("kage", R.drawable.mapsheet_kage),
    KAI("kai", R.drawable.mapsheet_kai),
    MERLO("merlo", R.drawable.mapsheet_merlo),
    LYRA("lyra", R.drawable.mapsheet_lyra),
    KAEPTN_REX("kaeptn-rex", R.drawable.mapsheet_rex),
    CRASH_DUMMY("crash-dummy", R.drawable.mapsheet_dummy),
    FROST("frost", R.drawable.mapsheet_frost),
    SIR_BRECHT_BLITZ("sir-brecht-blitz", R.drawable.mapsheet_sirbrechtblitz),
    KAEPTN_REX_JAEGER("kaeptn-rex-jaeger", R.drawable.mapsheet_rexjaeger),
    GLITCH("glitch", R.drawable.mapsheet_glitch);

    companion object {
        /** Sprite-Sheets: 16 Bilder nebeneinander */
        const val SHEET_FRAMES = 16

        /** Unbekannt (neuere Figur als diese App) oder ohne Wahl → Standard-Figur. */
        fun from(serverId: String?): GameCharacter = entries.firstOrNull { it.serverId == serverId } ?: JUNGE
    }
}
