package com.erumi.nativeapp

import com.erumi.nativeapp.core.database.DatabaseConverters
import com.erumi.nativeapp.shared.navigation.NavArgCodec
import com.erumi.nativeapp.shared.navigation.isRouteHidden
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreNavigationAndConvertersTest {

    @Test
    fun `NavArgCodec roundtrips reserved URL characters and unicode`() {
        val inputs = listOf(
            "https://example.com/anime/Fate%2Fstay+night?ep=1&lang=ja#top",
            "100% Pure + Action / Adventure",
            "転生したらスライムだった件 (S2)",
            ""
        )
        inputs.forEach { original ->
            val encoded = NavArgCodec.encode(original)
            assertFalse(encoded.contains('/'))
            assertFalse(encoded.contains('%'))
            assertFalse(encoded.contains('+'))
            assertEquals(original, NavArgCodec.decode(encoded))
        }
    }

    @Test
    fun `NavArgCodec decodes legacy URL-encoded routes as fallback`() {
        val legacy = "Attack+on+Titan%3A+Final"
        assertEquals("Attack on Titan: Final", NavArgCodec.decode(legacy))
    }

    @Test
    fun `DatabaseConverters preserves commas in string lists and reads legacy CSV`() {
        val converters = DatabaseConverters()
        val original = listOf("Slice of Life, Comedy", "Sci-Fi", "Action / Drama")
        val serialized = converters.fromStringList(original)
        assertEquals(original, converters.toStringList(serialized))

        assertEquals(emptyList<String>(), converters.toStringList(""))
        assertEquals(listOf("Action", "Fantasy", "Adventure"), converters.toStringList("Action,Fantasy,Adventure"))
    }

    @Test
    fun `isRouteHidden matches route boundaries accurately`() {
        val hidden = listOf("detail", "player", "manga_details")
        assertTrue(isRouteHidden("detail/abc", hidden))
        assertTrue(isRouteHidden("manga_details?url=123", hidden))
        assertTrue(isRouteHidden("player", hidden))
        assertFalse(isRouteHidden("details_tab", hidden))
        assertFalse(isRouteHidden("home", hidden))
        assertFalse(isRouteHidden(null, hidden))
    }

    @Test
    fun `NavArgCodec handles null, sentinel, and empty string lists`() {
        assertEquals("", NavArgCodec.decode(null))
        assertEquals("", NavArgCodec.decode("_"))
        assertEquals("", NavArgCodec.decode(""))
        val converters = DatabaseConverters()
        assertEquals(emptyList<String>(), converters.toStringList(converters.fromStringList(emptyList())))
    }
}
