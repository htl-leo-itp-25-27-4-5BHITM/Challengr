package com.challengrapp.challengr.map

import com.challengrapp.challengr.net.Api
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.PaintPropertyValue
import kotlin.math.roundToInt

/** Nachtfarben der Cartoon-Karte, gleiche Palette wie iOS `ToonMapNight`. Neue Farbe im Stil: hier eintragen (der Test prüft das). */
object ToonMapNight {
    val palette = mapOf(
        "#f7e7c6" to "#232a4d", "#f3dcb4" to "#28305a", // Boden, Wohngebiet
        "#5fbf4a" to "#1d4a4a", "#9be06a" to "#27595a", "#7fd85a" to "#235550", // Wald, Wiese, Park
        "#ffd76a" to "#4d4568", "#ffb36b" to "#54406a", "#5cc96a" to "#256158", // Schule, Spielplatz, Sportplatz
        "#4fc3ff" to "#2a6cc4", "#1b7fd1" to "#5aa2ee", // Wasser, Ufer
        "#8a6b5a" to "#5a5478", "#e9b97a" to "#6a6590", // Schienen, Wege
        "#2a1418" to "#12152e", "#ffffff" to "#6f7db3", "#ffd23f" to "#c99a3c", // Straßenrand, Straße, Hauptstraße
        "#ff8a7a" to "#5d4373", "#ffc46b" to "#63537a", "#c9a2ff" to "#51478c", "#8fd3ff" to "#384372", // Häuser
    )
    /** Ein schmaler Bach geht in der Farbe der Seen unter. */
    val layerPalette = mapOf("river" to "#5aa2ee")
    /** Schrift dreht sich um: hell auf dunklem Rand. */
    val textPalette = mapOf("#2a1418" to "#ffffff", "#ffffff" to "#12152e")

    class DayColor(val layer: String, val property: String, val value: JsonElement) {
        val isText get() = property.startsWith("text")
    }

    /** Alle Farb-Eigenschaften aus dem Stil mit ihrem Tagwert. */
    fun dayColors(styleJson: String): List<DayColor> =
        Api.json.parseToJsonElement(styleJson).jsonObject.getValue("layers").jsonArray.flatMap { layer ->
            val id = layer.jsonObject.getValue("id").jsonPrimitive.content
            layer.jsonObject["paint"]?.jsonObject.orEmpty().filterKeys { it.endsWith("-color") }.map { DayColor(id, it.key, it.value) }
        }

    fun colorAt(color: DayColor, night: Double): JsonElement {
        val special = layerPalette[color.layer]
        val day = (color.value as? JsonPrimitive)?.content
        return if (special != null && day != null) JsonPrimitive(blend(day, special, night)) else recolor(color.value, night, color.isText)
    }

    /** Ersetzt alle Farben in einem Stil-Ausdruck (auch verschachtelt in „match“). */
    fun recolor(value: JsonElement, night: Double, text: Boolean): JsonElement {
        if (value is JsonArray) return JsonArray(value.map { recolor(it, night, text) })
        val day = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return value
        val dark = (if (text) textPalette else palette)[day] ?: return value
        // Schrift springt um, dazwischen wäre sie grau auf grau
        return JsonPrimitive(blend(day, dark, if (text) (if (night >= 0.5) 1.0 else 0.0) else night))
    }

    fun blend(a: String, b: String, t: Double): String = "#" + (0..2).joinToString("") { i ->
        val (x, y) = listOf(a, b).map { it.substring(1 + 2 * i, 3 + 2 * i).toInt(16) }
        (x + (y - x) * t).roundToInt().toString(16).padStart(2, '0')
    }

    /** Reichweiten-Kreis: Das dunkle Rot vom Tag geht auf dunklem Boden unter, nachts heller. */
    fun rangeColor(night: Double) = blend("#ba1f33", "#ff6b74", night)

    fun apply(night: Double, colors: List<DayColor>, style: Style) {
        colors.forEach { color ->
            val value = colorAt(color, night)
            val property: PaintPropertyValue<*> =
                if (value is JsonPrimitive) PaintPropertyValue(color.property, value.content)
                else PaintPropertyValue(color.property, Expression.Converter.convert(value.toString()))
            style.getLayer(color.layer)?.setProperties(property)
        }
    }
}
