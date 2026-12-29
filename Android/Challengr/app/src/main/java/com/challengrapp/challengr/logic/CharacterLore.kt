package com.challengrapp.challengr.logic

import com.challengrapp.challengr.R

/** Steckbrief einer Figur; Texte wie iOS `CharacterLore.swift`. `victory` sagt sie nach einem Sieg zum Verlierer. */
class CharacterLore(val tagline: Int, val chapter: Int, val story: Int, val motto: Int, val victory: List<Int>)

val GameCharacter.lore: CharacterLore get() = when (this) {
    GameCharacter.JUNGE -> CharacterLore(R.string.lore_tagline_junge, R.string.lore_chaptertitle_junge, R.string.lore_story_junge, R.string.lore_motto_junge, listOf(R.string.lore_win_junge_1, R.string.lore_win_junge_2))
    GameCharacter.MAEDCHEN -> CharacterLore(R.string.lore_tagline_junge, R.string.lore_chaptertitle_maedchen, R.string.lore_story_maedchen, R.string.lore_motto_maedchen, listOf(R.string.lore_win_maedchen_1, R.string.lore_win_maedchen_2))
    GameCharacter.SIR_BRECHT -> CharacterLore(R.string.lore_tagline_sir_brecht, R.string.lore_chaptertitle_sir_brecht, R.string.lore_story_sir_brecht, R.string.lore_motto_sir_brecht, listOf(R.string.lore_win_sir_brecht_1, R.string.lore_win_sir_brecht_2))
    GameCharacter.RAGNAR -> CharacterLore(R.string.lore_tagline_ragnar, R.string.lore_chaptertitle_ragnar, R.string.lore_story_ragnar, R.string.lore_motto_ragnar, listOf(R.string.lore_win_ragnar_1, R.string.lore_win_ragnar_2))
    GameCharacter.HAYATO -> CharacterLore(R.string.lore_tagline_hayato, R.string.lore_chaptertitle_hayato, R.string.lore_story_hayato, R.string.lore_motto_hayato, listOf(R.string.lore_win_hayato_1, R.string.lore_win_hayato_2))
    GameCharacter.KAGE -> CharacterLore(R.string.lore_tagline_kage, R.string.lore_chaptertitle_kage, R.string.lore_story_kage, R.string.lore_motto_kage, listOf(R.string.lore_win_kage_1, R.string.lore_win_kage_2))
    GameCharacter.KAI -> CharacterLore(R.string.lore_tagline_kai, R.string.lore_chaptertitle_kai, R.string.lore_story_kai, R.string.lore_motto_kai, listOf(R.string.lore_win_kai_1, R.string.lore_win_kai_2))
    GameCharacter.MERLO -> CharacterLore(R.string.lore_tagline_merlo, R.string.lore_chaptertitle_merlo, R.string.lore_story_merlo, R.string.lore_motto_merlo, listOf(R.string.lore_win_merlo_1, R.string.lore_win_merlo_2))
    GameCharacter.LYRA -> CharacterLore(R.string.lore_tagline_lyra, R.string.lore_chaptertitle_lyra, R.string.lore_story_lyra, R.string.lore_motto_lyra, listOf(R.string.lore_win_lyra_1, R.string.lore_win_lyra_2))
    GameCharacter.KAEPTN_REX -> CharacterLore(R.string.lore_tagline_kaeptn_rex, R.string.lore_chaptertitle_kaeptn_rex, R.string.lore_story_kaeptn_rex, R.string.lore_motto_kaeptn_rex, listOf(R.string.lore_win_kaeptn_rex_1, R.string.lore_win_kaeptn_rex_2))
    GameCharacter.CRASH_DUMMY -> CharacterLore(R.string.lore_tagline_crash_dummy, R.string.lore_chaptertitle_crash_dummy, R.string.lore_story_crash_dummy, R.string.lore_motto_crash_dummy, listOf(R.string.lore_win_crash_dummy_1, R.string.lore_win_crash_dummy_2))
    GameCharacter.FROST -> CharacterLore(R.string.lore_tagline_frost, R.string.lore_chaptertitle_frost, R.string.lore_story_frost, R.string.lore_motto_frost, listOf(R.string.lore_win_frost_1, R.string.lore_win_frost_2))
    GameCharacter.SIR_BRECHT_BLITZ -> CharacterLore(R.string.lore_tagline_sir_brecht_blitz, R.string.lore_chaptertitle_sir_brecht_blitz, R.string.lore_story_sir_brecht_blitz, R.string.lore_motto_sir_brecht_blitz, listOf(R.string.lore_win_sir_brecht_blitz_1, R.string.lore_win_sir_brecht_blitz_2))
    GameCharacter.KAEPTN_REX_JAEGER -> CharacterLore(R.string.lore_tagline_kaeptn_rex_jaeger, R.string.lore_chaptertitle_kaeptn_rex_jaeger, R.string.lore_story_kaeptn_rex_jaeger, R.string.lore_motto_kaeptn_rex_jaeger, listOf(R.string.lore_win_kaeptn_rex_jaeger_1, R.string.lore_win_kaeptn_rex_jaeger_2))
    GameCharacter.GLITCH -> CharacterLore(R.string.lore_tagline_glitch, R.string.lore_chaptertitle_glitch, R.string.lore_story_glitch, R.string.lore_motto_glitch, listOf(R.string.lore_win_glitch_1, R.string.lore_win_glitch_2))
}

/** Skins zählen wie ihre Figur. */
private val GameCharacter.base: GameCharacter get() = when (this) {
    GameCharacter.SIR_BRECHT_BLITZ -> GameCharacter.SIR_BRECHT
    GameCharacter.KAEPTN_REX_JAEGER -> GameCharacter.KAEPTN_REX
    else -> this
}

private val rivals = listOf(
    GameCharacter.JUNGE to GameCharacter.MAEDCHEN, GameCharacter.SIR_BRECHT to GameCharacter.RAGNAR, GameCharacter.HAYATO to GameCharacter.KAGE,
    GameCharacter.MERLO to GameCharacter.KAEPTN_REX, GameCharacter.KAI to GameCharacter.LYRA,
)

/** Erzrivale; bei Skins der ihrer Figur. */
val GameCharacter.rival: GameCharacter? get() = rivals.firstNotNullOfOrNull { (a, b) -> if (a == base) b else if (b == base) a else null }

fun GameCharacter.isRival(other: GameCharacter) = rival == other.base
