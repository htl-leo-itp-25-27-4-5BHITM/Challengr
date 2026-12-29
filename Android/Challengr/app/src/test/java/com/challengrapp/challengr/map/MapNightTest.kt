package com.challengrapp.challengr.map

import com.challengrapp.challengr.logic.GeoPoint
import com.challengrapp.challengr.logic.SkyCycle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class MapNightTest {
    private val colors = ToonMapNight.dayColors(File("src/main/assets/ToonMapStyle.json").readText())
    private val linz = GeoPoint(48.27, 14.25)

    private fun hexIn(value: JsonElement): List<String> = when (value) {
        is JsonArray -> value.flatMap(::hexIn)
        is JsonPrimitive -> listOf(value.content).filter { it.startsWith("#") }
        else -> emptyList()
    }

    @Test
    fun `Jede Farbe der Karte hat eine Nachtfarbe`() {
        assertTrue(colors.isNotEmpty())
        val missing = colors.flatMap { c -> hexIn(c.value).filter { it !in if (c.isText) ToonMapNight.textPalette else ToonMapNight.palette } }
        assertEquals(emptyList<String>(), missing)
        assertTrue(ToonMapNight.layerPalette.keys.all { id -> colors.any { it.layer == id } })
    }

    @Test
    fun `Am Tag bleibt der Stil unveraendert, nachts auch Verschachteltes dunkel`() {
        colors.forEach { assertEquals(it.value, ToonMapNight.colorAt(it, 0.0)) }
        val road = Json.parseToJsonElement("""["match",["get","class"],["primary"],"#ffd23f","#ffffff"]""")
        assertEquals("""["match",["get","class"],["primary"],"#c99a3c","#6f7db3"]""", ToonMapNight.recolor(road, 1.0, text = false).toString())
        assertEquals(JsonPrimitive("#ffffff"), ToonMapNight.recolor(JsonPrimitive("#2a1418"), 1.0, text = true))
    }

    @Test
    fun `Nacht folgt dem Sonnenstand`() {
        assertEquals(33.0, SkyCycle.sunElevation(Instant.parse("2026-10-14T11:00:00Z"), linz), 3.0)
        assertEquals(0.0, SkyCycle.night(Instant.parse("2026-10-14T11:00:00Z"), linz), 0.0)
        assertEquals(1.0, SkyCycle.night(Instant.parse("2026-10-14T21:00:00Z"), linz), 0.0)
        assertEquals(0.0, SkyCycle.glow(0.2), 0.0)
        assertEquals(1.0, SkyCycle.glow(0.8), 0.0)
    }
}
