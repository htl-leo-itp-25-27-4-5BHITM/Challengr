package com.challengrapp.challengr.logic

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.challengrapp.challengr.R

/**
 * Der Server schickt Challenges und Ablehnungsgründe immer auf Deutsch; hier hängen die Übersetzungen dran
 * (wie iOS `ServerText`). Unbekannte Texte bleiben, wie sie sind.
 */
object ServerText {
    private val known = mapOf(
        "Mit diesem Spieler läuft schon eine offene Challenge" to R.string.reject_open,
        "Spieler ist gerade in einem Battle" to R.string.reject_opponent_busy,
        "Du bist gerade in einem Battle" to R.string.reject_self_busy,
        "Dieser Spieler ist nicht erreichbar" to R.string.reject_unreachable,
        "Diese Challenge ist gerade nicht verfügbar" to R.string.reject_challenge,
        "Bitte eine Challenge wählen" to R.string.reject_choose,
        "Für diese Liga gibt es noch keine Challenges" to R.string.reject_empty_league,
        "Reaktions-Test: Tippe sofort, wenn der Bildschirm grün wird." to R.string.challenge_reaction,
        "Zeitgefühl: Stoppe genau nach der Zielzeit – ohne Uhr." to R.string.challenge_timing,
        "Sprint-Challenge: Laufe in 15 Sekunden so weit wie möglich." to R.string.challenge_sprint,
        "Kompass-Präzision: Richte dich auf einen zufälligen Zielwinkel aus." to R.string.challenge_compass,
        "Shake-Challenge: Schüttle das iPhone 5 Sekunden lang maximal." to R.string.challenge_shake,
        "Länder-Kompass: Zeig in die Richtung des Landes – wer genauer zeigt, gewinnt." to R.string.challenge_country,
        "Wer traut sich, 10 Sekunden laut ein Lied in der Öffentlichkeit zu singen?" to R.string.challenge_sing,
        "Wer traut sich, 30 Sekunden in Superheld-Pose stehen zu bleiben?" to R.string.challenge_pose,
        "Wer traut sich, 1 Minute lang nur in Reimen zu sprechen?" to R.string.challenge_rhyme,
        "Den Namen gibt es schon – such dir einen anderen aus" to R.string.name_taken,
        "Der Name braucht mindestens 3 Zeichen" to R.string.rename_rules,
        "Der Name darf höchstens 20 Zeichen haben" to R.string.rename_rules,
        "Erlaubt sind Buchstaben, Zahlen, Leerzeichen, _ . und -" to R.string.rename_rules,
        "Dieser Name ist nicht erlaubt" to R.string.name_not_allowed,
        "Quiz-Show: 4 Fragen" to R.string.challenge_quiz4,
        "Quiz-Show: 6 Fragen" to R.string.challenge_quiz6,
    )

    fun resource(text: String): Int? = known[text]
}

@Composable
fun serverText(text: String): String = ServerText.resource(text)?.let { stringResource(it) } ?: text
