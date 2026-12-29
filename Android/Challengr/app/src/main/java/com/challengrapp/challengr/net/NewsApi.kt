package com.challengrapp.challengr.net

import android.content.Context
import androidx.core.content.edit
import com.challengrapp.challengr.logic.GameCharacter
import kotlinx.serialization.Serializable

@Serializable
data class AnnouncementDto(val id: Long, val text: String)

/** Was die Karte beim Öffnen einmal meldet: Ankündigung aus dem Dashboard und neu freigeschaltete Figuren. */
object NewsApi {
    private fun prefs(context: Context) = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** Noch nicht gezeigte Ankündigung; der Server antwortet leer, wenn es keine gibt. */
    suspend fun newAnnouncement(context: Context): AnnouncementDto? {
        val body = Api.get("api/announcement")
        if (body.isBlank()) return null
        val news: AnnouncementDto = Api.json.decodeFromString(body)
        return news.takeIf { prefs(context).getLong("seenAnnouncement", -1) != it.id }
    }

    fun announcementSeen(context: Context, id: Long) = prefs(context).edit { putLong("seenAnnouncement", id) }

    /** Seit dem letzten Nachsehen freigeschaltet. */
    suspend fun newlyUnlocked(context: Context, playerId: String): GameCharacter? {
        val unlocked = ProfileApi.characters(playerId).filter { it.unlocked }.map { it.id }.toSet()
        val key = "unlocked.$playerId"
        val known = prefs(context).getStringSet(key, null)
        prefs(context).edit { putStringSet(key, unlocked) }
        return firstNew(unlocked, known)
    }

    /** Beim allerersten Mal (`known` fehlt) keine Meldung, sonst käme eine für jede Start-Figur. */
    internal fun firstNew(unlocked: Set<String>, known: Set<String>?): GameCharacter? =
        if (known == null) null else GameCharacter.entries.firstOrNull { it.serverId in unlocked - known }
}
