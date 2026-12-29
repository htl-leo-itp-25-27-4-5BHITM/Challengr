package com.challengrapp.challengr.logic

import com.challengrapp.challengr.R

/** Spielfiguren mit Server-ID, Karten-Animation und großem Bild von vorne (wie iOS `GameCharacter`). */
enum class GameCharacter(val serverId: String, val mapSheet: Int, val figure: Int) {
    JUNGE("junge", R.drawable.mapsheet_junge, R.drawable.figure_junge),
    MAEDCHEN("maedchen", R.drawable.mapsheet_maedchen, R.drawable.figure_maedchen),
    SIR_BRECHT("sir-brecht", R.drawable.mapsheet_sirbrecht, R.drawable.figure_sirbrecht),
    RAGNAR("ragnar", R.drawable.mapsheet_ragnar, R.drawable.figure_ragnar),
    HAYATO("hayato", R.drawable.mapsheet_hayato, R.drawable.figure_hayato),
    KAGE("kage", R.drawable.mapsheet_kage, R.drawable.figure_kage),
    KAI("kai", R.drawable.mapsheet_kai, R.drawable.figure_kai),
    MERLO("merlo", R.drawable.mapsheet_merlo, R.drawable.figure_merlo),
    LYRA("lyra", R.drawable.mapsheet_lyra, R.drawable.figure_lyra),
    KAEPTN_REX("kaeptn-rex", R.drawable.mapsheet_rex, R.drawable.figure_rex),
    CRASH_DUMMY("crash-dummy", R.drawable.mapsheet_dummy, R.drawable.figure_dummy),
    FROST("frost", R.drawable.mapsheet_frost, R.drawable.figure_frost),
    SIR_BRECHT_BLITZ("sir-brecht-blitz", R.drawable.mapsheet_sirbrechtblitz, R.drawable.figure_sirbrechtblitz),
    KAEPTN_REX_JAEGER("kaeptn-rex-jaeger", R.drawable.mapsheet_rexjaeger, R.drawable.figure_rexjaeger),
    GLITCH("glitch", R.drawable.mapsheet_glitch, R.drawable.figure_glitch);

    companion object {
        /** Sprite-Sheets: 16 Bilder nebeneinander */
        const val SHEET_FRAMES = 16

        /** Unbekannt (neuere Figur als diese App) oder ohne Wahl → Standard-Figur. */
        fun from(serverId: String?): GameCharacter = entries.firstOrNull { it.serverId == serverId } ?: JUNGE
    }
}
