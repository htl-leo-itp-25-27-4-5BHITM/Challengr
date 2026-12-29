package com.challengrapp.challengr.logic

import com.challengrapp.challengr.R
import com.challengrapp.challengr.net.Api

/** Wie `PushService.Kind` im Backend, soweit ein Tipp darauf etwas öffnet */
enum class PushKind {
    CHALLENGE, GIFT, FRIEND_REQUEST, FRIEND_ACCEPTED;

    companion object {
        fun from(name: String?): PushKind? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Texte der Mitteilungen: Der Server schickt den deutschen Satz als Schlüssel (`title_key`, `%@` = Platzhalter)
 * und die Werte dazu als JSON-Liste. Unbekannte Schlüssel zeigen den fertigen deutschen Satz.
 */
object PushText {
    private val known = mapOf(
        "⚔️ %@ fordert dich heraus!" to R.string.push_challenge,
        "Quiz-Show in der Liga – schnell öffnen, die Anfrage läuft nach einer Minute ab." to R.string.push_league_quiz,
        "Real-Life-Challenge in der Liga – schnell öffnen, die Anfrage läuft nach einer Minute ab." to R.string.push_league_reallife,
        "Friendly – schnell öffnen, die Anfrage läuft nach einer Minute ab." to R.string.push_friendly,
        "Quiz-Show (Friendly) – schnell öffnen, die Anfrage läuft nach einer Minute ab." to R.string.push_friendly_quiz,
        "🎁 Geschenk von %@" to R.string.push_gift,
        "Mach es auf – drin steckt ein Sticker." to R.string.push_gift_text,
        "👋 Freundschaftsanfrage" to R.string.push_friend_request,
        "%@ möchte mit dir befreundet sein." to R.string.push_friend_request_text,
        "🤝 Neuer Freund" to R.string.push_friend_new,
        "%@ hat deine Anfrage angenommen." to R.string.push_friend_new_text,
        "👑 Kopfgeld auf dich!" to R.string.push_bounty,
        "Du bist die Nummer 1 – jetzt jagen dich alle. Wer dich besiegt, kassiert %@ Bonus-Trophäen." to R.string.push_bounty_text,
        "💀 Kopfgeld kassiert" to R.string.push_bounty_lost,
        "%@ hat dich erwischt und trägt jetzt das Kopfgeld. Hol es dir zurück!" to R.string.push_bounty_lost_text,
    )

    fun resource(key: String?): Int? = known[key]

    /** `part` = "title" oder "body"; `null`, wenn die Nachricht gar keinen Text hat. */
    fun of(data: Map<String, String>, part: String, translate: (Int, Array<String>) -> String): String? {
        val fallback = data[part]?.takeIf { it.isNotBlank() }
        val text = resource(data["${part}_key"]) ?: return fallback
        val args = try {
            Api.json.decodeFromString<List<String>>(data["${part}_args"] ?: "[]")
        } catch (_: IllegalArgumentException) {
            return fallback
        }
        val needed = data["${part}_key"].orEmpty().split("%@").size - 1
        return if (args.size < needed) fallback else translate(text, args.toTypedArray())
    }
}
