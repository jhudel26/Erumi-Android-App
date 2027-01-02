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
        assertEquals("https://mangadex.org/", MangaHttpClient.refererForImageUrl("https://uploads.mangadex.org/data/abc/1.png"))
        assertEquals("https://www.manganato.gg/", MangaHttpClient.refererForImageUrl("https://s1.nelomanga.com/ch1/1.webp"))
        assertEquals("https://asuracomic.net/", MangaHttpClient.refererForImageUrl("https://gg.asuracomic.net/storage/media/1.webp"))
        assertEquals("https://asurascans.com/", MangaHttpClient.refererForImageUrl("https://cdn.asurascans.com/storage/media/1.webp"))
        assertEquals("https://flamecomics.xyz/", MangaHttpClient.refererForImageUrl("https://cdn.flamecomics.xyz/uploads/1.png"))
        assertEquals("https://manhuascan.io/", MangaHttpClient.refererForImageUrl("https://img.manhuaus.com/ch/1.jpg"))
        assertEquals("https://manhuascan.us/", MangaHttpClient.refererForImageUrl("https://cdn.manhuascan.us/ch/1.jpg"))
        assertEquals("https://manhuaplus.org/", MangaHttpClient.refererForImageUrl("https://manhuaplus.org/wp-content/1.jpg"))
        assertNull(MangaHttpClient.refererForImageUrl("https://example.com/image.jpg"))
        // Keyword in path/slug must NOT bleed referer for unrelated hosts
        assertNull(MangaHttpClient.refererForImageUrl("https://cdn.other.com/asura-king/01.jpg"))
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
        assertEquals("mangadex", manager.findSourceForUrl("https://mangadex.org/title/abc-123")?.info?.id)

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

    @Test
    fun `ManganatoSource paginates chapter API beyond default 50 limit`() = runBlocking {
        val mangaUrl = "https://www.manganato.gg/manga/after-turning-back-time-i-want-to-live-a-different-life"
        val requestedUrls = mutableListOf<String>()

        fun chaptersJson(range: IntProgression): String = range.joinToString(",") { n ->
            """{"chapter_name":"Chapter $n","chapter_slug":"chapter-$n","chapter_num":$n,"updated_at":"2026-12-03T23:00:00.000000Z"}"""
        }

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val url = chain.request().url.toString()
                requestedUrls.add(url)
                val body = when {
                    url.contains("offset=0") -> """
                        {"success":true,"data":{"chapters":[${chaptersJson(54 downTo 5)}],"pagination":{"total":54,"limit":50,"offset":0,"has_more":true}}}
                    """.trimIndent()
                    url.contains("offset=50") -> """
                        {"success":true,"data":{"chapters":[${chaptersJson(4 downTo 1)}],"pagination":{"total":54,"limit":50,"offset":50,"has_more":false}}}
                    """.trimIndent()
                    else -> """{"success":false,"data":{"chapters":[]}}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val source = ManganatoSource(client = mockClient)
        val result = source.getChapters(mangaUrl)
        assertTrue(result is MangaResult.Success)
        val chapters = (result as MangaResult.Success).data
        assertEquals(54, chapters.size)
        assertEquals(54f, chapters.first().number)
        assertEquals(1f, chapters.last().number)
        assertTrue(requestedUrls.all { it.contains("limit=500") })
        assertTrue(requestedUrls.any { it.contains("offset=0") })
        assertTrue(requestedUrls.any { it.contains("offset=50") })
    }

    @Test
    fun `FlameComicsSource filters novels, searches, sorts, and paginates catalog`() = runBlocking {
        val seriesJson = (1..30).joinToString(",") { idx ->
            """{"series_id":$idx,"title":"Cultivation Saga $idx","cover":"cover.webp","type":"${if (idx == 30) "Web Novel" else if (idx % 2 == 0) "Manhwa" else "Manhua"}","categories":["Action","${if (idx <= 5) "Romance" else "Fantasy"}"],"status":"${if (idx <= 10) "Completed" else "Ongoing"}","likes":${idx * 10},"popularityRank":${31 - idx},"last_edit":${1000 + idx},"time":${2000 + idx}}"""
        }
        val html = """<html><head><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"series":[$seriesJson]}}}</script></head><body></body></html>"""
        var fetchCount = 0
        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                fetchCount++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(html.toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val source = FlameComicsSource(client = mockClient)
        val page1 = source.getPopular(1)
        assertTrue(page1 is MangaResult.Success)
        val p1 = (page1 as MangaResult.Success).data
        assertEquals(24, p1.items.size)
        assertTrue(p1.hasNextPage)

        val page2 = source.getPopular(2) as MangaResult.Success
        // 30 entries minus 1 Web Novel = 29 comics -> 5 on page 2
        assertEquals(5, page2.data.items.size)
        assertTrue(!page2.data.hasNextPage)

        val romance = source.getByGenre("Romance", 1) as MangaResult.Success
        assertEquals(5, romance.data.items.size)

        val search = source.search("Saga 12", 1) as MangaResult.Success
        assertEquals(1, search.data.items.size)
        assertEquals("Cultivation Saga 12", search.data.items.first().title)

        // All 4 calls served from the 5-minute in-memory catalog cache
        assertEquals(1, fetchCount)
    }

    @Test
    fun `AsuraScansSource parses escaped Astro ChapterReader props and chapters-merged URLs`() = runBlocking {
        val chapterUrl = "https://asurascans.com/comics/the-kings-avatar-c987e2a8/chapter/0"
        val html = """
            <html><body>
                <img src="https://cdn.asurascans.com/asura-images/covers/the-kings-avatar.be9bd6-400.webp" alt="cover"/>
                <astro-island component-url="/_astro/ChapterReader.Cwvn0HUs.js" props="{&quot;seriesCover&quot;:[0,&quot;https://cdn.asurascans.com/asura-images/covers/the-kings-avatar.webp&quot;],&quot;pages&quot;:[1,[[0,{&quot;url&quot;:[0,&quot;https://cdn.asurascans.com/asura-images/chapters-merged/the-kings-avatar/157734/001.webp?v=1791412460&quot;],&quot;width&quot;:[0,1920],&quot;height&quot;:[0,1286]}],[0,{&quot;url&quot;:[0,&quot;https://cdn.asurascans.com/asura-images/chapters-merged/the-kings-avatar/157734/002.webp?v=1791412460&quot;],&quot;width&quot;:[0,1200],&quot;height&quot;:[0,2503]}]]]}">
                    <img src="https://cdn.asurascans.com/asura-images/chapters-merged/the-kings-avatar/157734/001.webp?v=1791412460" data-page-index="0"/>
                    <img src="https://cdn.asurascans.com/asura-images/chapters-merged/the-kings-avatar/157734/002.webp?v=1791412460" data-page-index="1"/>
                </astro-island>
            </body></html>
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(html.toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val source = AsuraScansSource(client = mockClient)
        val result = source.getChapterPages(chapterUrl)
        assertTrue(result is MangaResult.Success)
        val pages = (result as MangaResult.Success).data
        assertEquals(2, pages.size)
        assertEquals(
            "https://cdn.asurascans.com/asura-images/chapters-merged/the-kings-avatar/157734/001.webp?v=1791412460",
            pages[0].imageUrl
        )
        assertEquals(
            "https://cdn.asurascans.com/asura-images/chapters-merged/the-kings-avatar/157734/002.webp?v=1791412460",
            pages[1].imageUrl
        )
    }

    @Test
    fun `AsuraScansSource fallback parses data-page-index images with query params`() = runBlocking {
        val chapterUrl = "https://asurascans.com/comics/test-cover-story/chapter/0"
        val html = """
            <html><body>
                <img src="https://cdn.asurascans.com/asura-images/covers/test-cover-story.webp" alt="cover"/>
                <img src="https://cdn.asurascans.com/asura-images/chapters-merged/test-cover-story/1/002.webp?v=123" data-page-index="1"/>
                <img src="https://cdn.asurascans.com/asura-images/chapters-merged/test-cover-story/1/001.webp?v=123" data-page-index="0"/>
            </body></html>
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(html.toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val source = AsuraScansSource(client = mockClient)
        val result = source.getChapterPages(chapterUrl)
        assertTrue(result is MangaResult.Success)
        val pages = (result as MangaResult.Success).data
        assertEquals(2, pages.size)
        assertEquals(
            "https://cdn.asurascans.com/asura-images/chapters-merged/test-cover-story/1/001.webp?v=123",
            pages[0].imageUrl
        )
        assertEquals(
            "https://cdn.asurascans.com/asura-images/chapters-merged/test-cover-story/1/002.webp?v=123",
            pages[1].imageUrl
        )
    }

    @Test
    fun `refererForImageUrl rejects lookalike spoofed domains`() {
        assertNull(MangaHttpClient.refererForImageUrl("https://evil-manhuaplus.example/img.jpg"))
        assertNull(MangaHttpClient.refererForImageUrl("https://notmangadex.org/img.jpg"))
        assertNull(MangaHttpClient.refererForImageUrl("https://fakeasurascans.com/img.jpg"))
        assertNull(MangaHttpClient.refererForImageUrl("https://evil-elftoon.net/img.jpg"))
    }

    @Test
    fun `AsuraScansSource returns MangaResult Error on HTTP 403 and 500`() = runBlocking {
        for (code in listOf(403, 500)) {
            val mockClient = OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("ERR")
                        .body("blocked".toResponseBody("text/html".toMediaType()))
                        .build()
                })
                .build()
            val source = AsuraScansSource(client = mockClient)
            val result = source.getChapterPages("https://asuracomic.net/series/test/chapter/1")
            assertTrue("Expected Error for HTTP $code", result is MangaResult.Error)
        }
    }

    @Test
    fun `userAgentForImageUrl uses app UA for MangaDex hosts only`() {
        assertEquals(
            MangaHttpClient.MANGADEX_USER_AGENT,
            MangaHttpClient.userAgentForImageUrl("https://uploads.mangadex.org/covers/abc/def.512.jpg")
        )
        assertEquals(
            MangaHttpClient.MANGADEX_USER_AGENT,
            MangaHttpClient.userAgentForImageUrl("https://s2.mangadex.network/data/hash/1.png")
        )
        assertEquals(
            MangaHttpClient.USER_AGENT,
            MangaHttpClient.userAgentForImageUrl("https://cdn.asurascans.com/img/1.webp")
        )
        assertEquals(
            MangaHttpClient.USER_AGENT,
            MangaHttpClient.userAgentForImageUrl("https://evil-mangadex.example/img.jpg")
        )
    }
}
