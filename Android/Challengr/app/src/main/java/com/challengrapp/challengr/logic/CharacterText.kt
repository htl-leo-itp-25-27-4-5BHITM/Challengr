package com.challengrapp.challengr.logic

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.challengrapp.challengr.R
import com.challengrapp.challengr.net.CharacterUnlockDto

@Composable
fun characterName(character: GameCharacter): String = when (character) {
    GameCharacter.JUNGE -> stringResource(R.string.character_boy)
    GameCharacter.MAEDCHEN -> stringResource(R.string.character_girl)
    GameCharacter.SIR_BRECHT -> "Sir Brecht"
    GameCharacter.RAGNAR -> "Ragnar"
    GameCharacter.HAYATO -> "Hayato"
    GameCharacter.KAGE -> "Kage"
    GameCharacter.KAI -> "Kai"
    GameCharacter.MERLO -> "Merlo"
    GameCharacter.LYRA -> "Lyra"
    GameCharacter.KAEPTN_REX -> stringResource(R.string.character_rex)
    GameCharacter.CRASH_DUMMY -> stringResource(R.string.character_dummy)
    GameCharacter.FROST -> "Frost"
    GameCharacter.SIR_BRECHT_BLITZ -> stringResource(R.string.character_brecht_blitz)
    GameCharacter.KAEPTN_REX_JAEGER -> stringResource(R.string.character_rex_hunter)
    GameCharacter.GLITCH -> "Glitch"
}

/** Was für eine gesperrte Figur noch fehlt, z. B. „1/3 Siege“. Geheimes wird nicht verraten, Unbekanntes auch nicht. */
@Composable
fun unlockText(unlock: CharacterUnlockDto): String {
    val text = when (unlock.requirement) {
        "WINS" -> R.string.unlock_wins
        "KNOWLEDGE_WINS" -> R.string.unlock_quiz_wins
        "CHECKINS" -> R.string.unlock_checkins
        "TROPHIES" -> R.string.unlock_trophies
        "BOUNTIES" -> R.string.unlock_bounties
        "EVENT" -> R.string.unlock_event
        else -> return "???"
    }
    return stringResource(text, unlock.progress, unlock.required)
}
