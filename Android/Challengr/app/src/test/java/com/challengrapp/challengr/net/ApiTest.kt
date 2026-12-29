package com.challengrapp.challengr.net

import com.challengrapp.challengr.auth.BanInfo
import com.challengrapp.challengr.auth.Refresh
import com.challengrapp.challengr.logic.GameCharacter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ApiTest {
    @Test
    fun `Nur ein abgelehntes Token meldet ab, keine Stoerung`() {
        assertEquals(Refresh.OK, Refresh.from(200))
        assertEquals(listOf(Refresh.REJECTED, Refresh.REJECTED), listOf(400, 401).map(Refresh::from))
        assertEquals(setOf(Refresh.UNREACHABLE), listOf(404, 408, 429, 500, 502, 503).map(Refresh::from).toSet())
    }

    @Test
    fun `Sperre mit Ende und Grund, andere 403 nicht`() {
        assertEquals(
            BanInfo(Instant.parse("2026-12-30T10:00:00Z"), "Beleidigung"),
            Api.banInfo("""{"error":"banned","message":"Player is banned","banUntil":"2026-12-30T10:00:00Z","banReason":"Beleidigung"}"""),
        )
        assertEquals(BanInfo(null, ""), Api.banInfo("""{"error":"banned","banUntil":"morgen"}"""))
        assertNull(Api.banInfo("""{"error":"forbidden"}"""))
        assertNull(Api.banInfo("Nicht erlaubt"))
        assertNull(Api.banInfo("[]"))
    }

    @Test
    fun `Neue Figur wird gemeldet, beim ersten Nachsehen nicht`() {
        assertNull(NewsApi.firstNew(setOf("junge", "lyra"), null))
        assertNull(NewsApi.firstNew(setOf("junge", "lyra"), setOf("junge", "lyra")))
        assertEquals(GameCharacter.LYRA, NewsApi.firstNew(setOf("junge", "lyra"), setOf("junge")))
        assertNull(NewsApi.firstNew(setOf("junge", "neu"), setOf("junge"))) // kennt diese App noch nicht
    }
}
