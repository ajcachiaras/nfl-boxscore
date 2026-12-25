package dev.boxscore.nfl.data

import kotlinx.serialization.json.*

/** Both feeds are undocumented, so every read is optional: a missing field gives null, never a crash. */
internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
internal operator fun JsonElement?.get(index: Int): JsonElement? = (this as? JsonArray)?.getOrNull(index)
internal val JsonElement?.list: List<JsonElement> get() = (this as? JsonArray).orEmpty()
internal val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.contentOrNull
internal val JsonElement?.num: Double? get() = (this as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
internal val JsonElement?.int: Int? get() = num?.toInt()
internal val JsonElement?.bool: Boolean get() = (this as? JsonPrimitive)?.booleanOrNull ?: false
