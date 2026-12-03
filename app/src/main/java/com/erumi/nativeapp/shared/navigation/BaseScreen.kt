package com.erumi.nativeapp.shared.navigation

import androidx.compose.ui.graphics.vector.ImageVector
import java.net.URLDecoder
import java.util.Base64

abstract class BaseScreen(
    open val route: String,
    open val title: String,
    open val icon: ImageVector? = null
)

/**
 * URL-safe Base64 route argument codec that avoids NavHost's double-decoding of `%` and `+`
 * and is safe in pure JVM unit tests (API 26+).
 */
object NavArgCodec {
    private const val EMPTY_SENTINEL = "_"

    fun encode(value: String?): String {
        if (value.isNullOrEmpty()) return EMPTY_SENTINEL
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(Charsets.UTF_8))
    }

    fun decode(encoded: String?): String {
        if (encoded.isNullOrEmpty() || encoded == EMPTY_SENTINEL) return ""
        return runCatching {
            val bytes = Base64.getUrlDecoder().decode(encoded)
            String(bytes, Charsets.UTF_8)
        }.getOrElse {
            // Backward-compatible fallback for legacy URL-encoded routes
            runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
        }
    }
}
