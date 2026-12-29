package com.challengrapp.challengr.battle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmotesTest {
    private val sent = mutableListOf<JsonObject>()
    private var online = true
    private val job = Job()
    private val emotes = Emotes("ich", CoroutineScope(job + Dispatchers.Default)) { if (online) sent.add(it) else false }
    private fun receive(json: String) = emotes.onMessage(Json.parseToJsonElement(json).jsonObject)

    @After
    fun stop() = job.cancel()

    @Test
    fun `Eigenes Emote erscheint nur, wenn es rausging`() {
        assertTrue(emotes.sendTo("mia", "👋"))
        assertEquals("""{"type":"send-emote","toId":"mia","emoji":"👋"}""", sent.single().toString())
        assertEquals("👋", emotes.visible.value["ich"]?.emoji)
        online = false
        assertFalse(emotes.sendTo("mia", "🔥"))
        assertEquals("👋", emotes.visible.value["ich"]?.emoji)
    }

    @Test
    fun `Emote vom anderen, das neuere gewinnt, Fremdes wird ignoriert`() {
        receive("""{"type":"emote","fromId":"mia","emoji":"🔥","sticker":"aura","battleId":null}""")
        receive("""{"type":"emote","fromId":"mia","emoji":"😎","sticker":null,"battleId":3}""")
        receive("""{"type":"sticker-stock","sticker":"aura","count":1}""")
        assertEquals(mapOf("mia" to "😎"), emotes.visible.value.mapValues { it.value.emoji })
    }

    @Test
    fun `Alle angebotenen Emotes kennt der Server`() {
        val server = File("../../../Backend/challengrbackend/src/main/java/boundary/GameSocket.java").readText()
            .substringAfter("List<String> EMOTES = List.of(").substringBefore(");")
        assertEquals(emptyList<String>(), Emotes.CHOICES.filter { "\"$it\"" !in server })
    }
}
