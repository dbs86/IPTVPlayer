package com.david.iptvplayer.data

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Xtream providers are inconsistent: the same field can be a string, a number or null
// depending on the panel, so everything is read leniently.

internal fun JsonObject.str(key: String): String? {
    val p = this[key] as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.content
}

internal fun JsonObject.int(key: String): Int? = str(key)?.toDoubleOrNull()?.toInt()
