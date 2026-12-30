package com.erumi.nativeapp.core.utils

import com.google.gson.Gson
import com.google.gson.JsonElement

/**
 * Shared JSON parsing utilities and singleton [Gson] instance across data sources.
 */
object JsonUtils {
    val gson: Gson = Gson()
}

fun JsonElement?.asStringOrNull(): String? =
    if (this != null && !isJsonNull && isJsonPrimitive) asString else null

fun JsonElement?.asIntOrNull(): Int? =
    if (this != null && !isJsonNull && isJsonPrimitive) runCatching { asInt }.getOrNull() else null

fun JsonElement?.asDoubleOrNull(): Double? =
    if (this != null && !isJsonNull && isJsonPrimitive) runCatching { asDouble }.getOrNull() else null
