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
        "Schrei-Challenge: Sei in 10 Sekunden so laut wie möglich." to R.string.challenge_loudness,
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
        "Schau heute bei Challengr vorbei" to R.string.quest_visit,
        "Spiele 2 Battles" to R.string.quest_play_2,
        "Gewinne 1 Liga-Battle" to R.string.quest_win_1,
        "Spiele 1 Quiz-Show" to R.string.quest_quiz_1,
        "Spiele 1 Real-Life-Challenge" to R.string.quest_reallife_1,
        "Spiele 1 Friendly" to R.string.quest_friendly_1,
        "Fordere einen Freund heraus" to R.string.quest_friend_1,
        "Check am Hotspot ein" to R.string.quest_checkin_1,
        "Spiele an 5 verschiedenen Tagen" to R.string.quest_days_5,
        "Spiele 10 Battles" to R.string.quest_battles_10,
        "Spiele 3 Quiz-Shows" to R.string.quest_quiz_3,
        "Check 2× am Hotspot ein" to R.string.quest_checkins_2,
        "Finde mindestens 1 Freund" to R.string.quest_friends_1,
        "Erledige 6 Tagesaufgaben" to R.string.quest_daily_6,
        "Spiele an 7 verschiedenen Tagen" to R.string.quest_days_7,
        "Spiele 15 Battles" to R.string.quest_battles_15,
        "Gewinne 5 Liga-Battles" to R.string.quest_wins_5,
        "Spiele 3 Real-Life-Challenges" to R.string.quest_reallife_3,
        "Fordere 3× einen Freund heraus" to R.string.quest_friend_3,
        "Erledige 10 Tagesaufgaben" to R.string.quest_daily_10,
        "Beta-Event: Crash-Test" to R.string.event_beta,
        "Nur in der Testphase – danach nie wieder!" to R.string.event_beta_text,
        "Winter-Event: Frost" to R.string.event_winter,
        "Bis 6. Jänner – hol dir die Eis-Boarderin!" to R.string.event_winter_text,
        "Ihr seid schon Freunde" to R.string.friends_already,
    )

    fun resource(text: String): Int? = known[text]
}

@Composable
fun serverText(text: String): String = ServerText.resource(text)?.let { stringResource(it) } ?: text
