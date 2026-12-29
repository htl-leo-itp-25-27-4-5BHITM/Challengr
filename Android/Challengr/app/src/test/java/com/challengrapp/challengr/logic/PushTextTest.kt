package com.challengrapp.challengr.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PushTextTest {
    private val service = File("../../../Backend/challengrbackend/src/main/java/control/PushService.java").readText()
    private fun shown(data: Map<String, String>, part: String = "title") = PushText.of(data, part) { id, args -> "$id:${args.joinToString()}" }

    @Test
    fun `Alle Mitteilungen vom Server sind uebersetzt`() {
        val keys = Regex("""text\("([^"]+)"[,)]""").findAll(service).map { it.groupValues[1] }.toList() +
            Regex("""case \w+ -> "([^"]+)";""").findAll(service).map { it.groupValues[1] }
        assertTrue("nur ${keys.size} Texte gefunden", keys.size >= 15)
        assertEquals(emptyList<String>(), keys.filter { PushText.resource(it) == null })
    }

    @Test
    fun `Name kommt aus den Werten`() {
        val data = mapOf("title" to "🎁 Geschenk von Mia", "title_key" to "🎁 Geschenk von %@", "title_args" to """["Mia \"M\""]""")
        assertEquals("${PushText.resource("🎁 Geschenk von %@")}:Mia \"M\"", shown(data))
    }

    @Test
    fun `Unbekannter oder kaputter Text zeigt den deutschen Satz`() {
        assertEquals("Neu!", shown(mapOf("title" to "Neu!", "title_key" to "Neu!", "title_args" to "[]")))
        assertEquals("Geschenk", shown(mapOf("title" to "Geschenk", "title_key" to "🎁 Geschenk von %@", "title_args" to "[]")))
        assertEquals("Geschenk", shown(mapOf("title" to "Geschenk", "title_key" to "🎁 Geschenk von %@", "title_args" to "kaputt")))
        assertNull(shown(emptyMap()))
    }

    @Test
    fun `Arten wie am Server, unbekannte oeffnen nichts`() {
        val kinds = Regex("""enum Kind \{([^}]+)}""").find(service)!!.groupValues[1].split(",").map { it.trim() }
        assertTrue(kinds.containsAll(PushKind.entries.map { it.name }))
        assertNull(PushKind.from("BOUNTY"))
        assertNull(PushKind.from(null))
    }
}
