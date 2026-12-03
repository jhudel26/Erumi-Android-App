package com.erumi.nativeapp

import com.erumi.nativeapp.manga.data.sources.AsuraScansSource
import com.erumi.nativeapp.manga.data.sources.ElfToonSource
import com.erumi.nativeapp.manga.data.sources.FlameComicsSource
import com.erumi.nativeapp.manga.data.sources.MangaHttpClient
import com.erumi.nativeapp.manga.data.sources.MangaSourceManager
import com.erumi.nativeapp.manga.data.sources.ManganatoSource
import com.erumi.nativeapp.manga.data.sources.ManhuaPlusSource
import com.erumi.nativeapp.manga.data.sources.ManhuaScanSource
import com.erumi.nativeapp.manga.domain.models.MangaResult
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaSourceAndRefererTest {

    @Test
    fun `refererForImageUrl resolves expected referer per CDN`() {
        assertEquals("https://elftoon.net/", MangaHttpClient.refererForImageUrl("https://cdn.elftoon.net/img/01.jpg"))
        assertEquals("https://www.manganato.gg/", MangaHttpClient.refererForImageUrl("https://s1.nelomanga.com/ch1/1.webp"))
        assertEquals("https://asuracomic.net/", MangaHttpClient.refererForImageUrl("https://gg.asuracomic.net/storage/media/1.webp"))
        assertEquals("https://asurascans.com/", MangaHttpClient.refererForImageUrl("https://cdn.asurascans.com/storage/media/1.webp"))
        assertEquals("https://flamecomics.xyz/", MangaHttpClient.refererForImageUrl("https://cdn.flamecomics.xyz/uploads/1.png"))
        assertEquals("https://manhuascan.io/", MangaHttpClient.refererForImageUrl("https://img.manhuaus.com/ch/1.jpg"))
        assertEquals("https://manhuascan.us/", MangaHttpClient.refererForImageUrl("https://cdn.manhuascan.us/ch/1.jpg"))
        assertEquals("https://manhuaplus.org/", MangaHttpClient.refererForImageUrl("https://manhuaplus.org/wp-content/1.jpg"))
        assertNull(MangaHttpClient.refererForImageUrl("https://example.com/image.jpg"))
    }

    @Test
    fun `MangaSourceManager resolves sources by URL and ID`() {
        val manager = MangaSourceManager()

        assertEquals(ElfToonSource.ID, manager.findSourceForUrl("https://elftoon.net/manga/solo")?.info?.id)
        assertEquals(ElfToonSource.ID, manager.findSourceForUrl("https://elftoon.net/series/asura-reborn")?.info?.id)
        assertEquals(ManganatoSource.ID, manager.findSourceForUrl("https://www.nelomanga.com/manga-abc")?.info?.id)
        assertEquals(AsuraScansSource.ID, manager.findSourceForUrl("https://asuracomic.net/series/test")?.info?.id)
        assertEquals(FlameComicsSource.ID, manager.findSourceForUrl("https://flamecomics.xyz/series/1")?.info?.id)
        assertEquals(ManhuaScanSource.ID, manager.findSourceForUrl("https://manhuascan.us/manga/test")?.info?.id)
        assertEquals(ManhuaPlusSource.ID, manager.findSourceForUrl("https://manhuaplus.org/manga/test")?.info?.id)

        assertEquals(ElfToonSource.ID, manager.findSourceForMangaId("${ElfToonSource.ID}:123")?.info?.id)
        assertNull(manager.findSourceForMangaId("unknown:123"))
    }

    @Test
    fun `ElfToonSource parses paginated chapters beyond chapter 100`() = runBlocking {
        val mangaUrl = "https://elftoon.net/series/comic/god-level-assassin-im-the-shadow"
        val page1Links = (1..100).joinToString("") { num ->
            """<a href="/series/comic/god-level-assassin-im-the-shadow/chapter/$num">Chapter $num</a>"""
        }
        val page2Links = (101..158).joinToString("") { num ->
            """<div data-chapter-row=""><svg class="lucide lucide-book-open"></svg><a href="/series/comic/god-level-assassin-im-the-shadow/chapter/$num">Chapter $num</a></div>"""
        }
        val lockedPage2Links = """
            <div data-chapter-row=""><svg class="lucide lucide-lock text-coin-500"></svg><a href="/series/comic/god-level-assassin-im-the-shadow/chapter/159">Chapter 159</a><span class="sr-only">Locked,</span></div>
            <div data-chapter-row=""><svg class="lucide lucide-lock text-coin-500"></svg><a href="/series/comic/god-level-assassin-im-the-shadow/chapter/160">Chapter 160</a><span class="sr-only">Locked,</span></div>
        """.trimIndent()
        val page1Html = """
            <html><body>
                <a href="/series/comic/god-level-assassin-im-the-shadow/chapter/1">Start Reading</a>
                <a href="/series/comic/other-series/chapter/999">Chapter 999</a>
                $page1Links
                <nav data-chapter-pagination="">
                    <a href="/series/comic/god-level-assassin-im-the-shadow">1</a>
                    <a href="/series/comic/god-level-assassin-im-the-shadow?page=2">2</a>
                    <a rel="next" href="/series/comic/god-level-assassin-im-the-shadow?page=2">Next</a>
                </nav>
            </body></html>
        """.trimIndent()
        val page2Html = """
            <html><body>
                <a href="/series/comic/god-level-assassin-im-the-shadow/chapter/1">Start Reading</a>
                $page2Links
                $lockedPage2Links
            </body></html>
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                val html = if (url.contains("page=2")) page2Html else page1Html
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(html.toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val source = ElfToonSource(client = mockClient)
        assertEquals(2, source.extractMaxChapterPage(Jsoup.parse(page1Html, mangaUrl)))

        val result = source.getChapters(mangaUrl)
        assertTrue(result is MangaResult.Success)
        val chapters = (result as MangaResult.Success).data
        assertEquals(158, chapters.size)
        assertEquals(158f, chapters.first().number)
        assertEquals(1f, chapters.last().number)
    }
}
