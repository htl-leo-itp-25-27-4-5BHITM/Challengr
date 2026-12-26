package com.challengrapp.challengr.net

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Felder aus Server-Nachrichten; fehlt ein Feld oder passt der Typ nicht, kommt `null`. */
private fun JsonObject.primitive(key: String) = this[key] as? JsonPrimitive

fun JsonObject.string(key: String): String? = primitive(key)?.contentOrNull
fun JsonObject.long(key: String): Long? = primitive(key)?.longOrNull
fun JsonObject.int(key: String): Int? = primitive(key)?.intOrNull
fun JsonObject.bool(key: String): Boolean? = primitive(key)?.booleanOrNull
fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
