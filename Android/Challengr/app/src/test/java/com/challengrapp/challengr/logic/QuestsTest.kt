package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.Api
import com.challengrapp.challengr.net.QuestBoardDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.Instant

class QuestsTest {
    private val server = File("../../../Backend/challengrbackend/src/main/java/control")

    @Test
    fun `Alle Aufgaben und Events vom Server sind uebersetzt`() {
        val catalog = File(server, "QuestCatalog.java").readText()
        val titles = Regex("""new Task\("\w+", "([^"]+)"""").findAll(catalog).map { it.groupValues[1] }.toList() +
            Regex("""new Event\("\w+", "([^"]+)", "([^"]+)"""").findAll(catalog).flatMap { it.groupValues.drop(1) }
        assertEquals(24, titles.size)
        assertEquals(emptyList<String>(), titles.filter { ServerText.resource(it) == null })
    }

    @Test
    fun `Jeder Sticker vom Server hat ein Bild`() {
        val catalog = File(server, "StickerCatalog.java").readText().substringAfter("FALLBACK").substringBefore(";")
        val ids = Regex("""Map.entry\("(\w+)"""").findAll(catalog).map { it.groupValues[1] }.toSet()
        assertEquals(ids, Sticker.entries.map { it.id }.toSet())
        assertNotNull(Sticker.from("aura"))
        assertNull(Sticker.from("neu"))
    }

    @Test
    fun `Zum Abholen zaehlt nur Geschafftes, das noch nicht geholt ist`() {
        val board: QuestBoardDto = Api.json.decodeFromString(
            """{"coins":120,"day":"2026-12-29","resetsAt":"2026-12-29T23:00:00Z","daily":[
            {"id":"VISIT","title":"x","icon":"y","target":1,"progress":1,"coins":10,"claimed":false,"sticker":true},
            {"id":"WIN_1","title":"x","icon":"y","target":1,"progress":2,"coins":30,"claimed":true,"sticker":false},
            {"id":"PLAY_2","title":"x","icon":"y","target":2,"progress":1,"coins":20,"claimed":false,"sticker":false}],
            "events":[{"id":"winter","title":"x","subtitle":"y","startsOn":"2026-11-06","endsOn":"2027-01-06","active":true,
            "rewardCharacter":"frost","rewardCoins":150,"tasks":[],"completed":true,"claimed":false}],"claimedSticker":null}"""
        )
        assertEquals(2, board.claimable)
        assertEquals(Instant.parse("2027-01-06T23:00:00Z"), board.events.single().end)
    }
}
