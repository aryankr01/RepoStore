package com.repostore.app.ui

import com.repostore.app.data.reading.*
import com.repostore.app.domain.*
import com.repostore.app.data.db.RepoEntity
import com.repostore.app.ui.navigation.Tab
import com.repostore.app.ui.screens.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class CatalogTest {
    @Test fun portalsResolveRealSiteMetadataAndRejectInsecureImages() {
        val row=Listing("Demo","example.org","https://example.org/app/")
        val site=homepage(row.target)!!
        val page=portalMetadata(row,site,"""
            <META content="http://insecure.org/img" property="og:image">
            <meta content='../preview.jpg?a=1&amp;b=2' property='og:image'>
            <link rel="icon" href="/favicon.ico">
            <link href="touch.png" rel="apple-touch-icon">
        """)
        assertEquals("https://example.org/preview.jpg?a=1&b=2",page.preview)
        assertEquals("https://example.org/app/touch.png",page.icon)
        assertEquals(row,portalMetadata(row,site,"<meta property='og:image' content='data:image/png,abc'>"))
    }

    @Test fun portalCacheSeparatesQueriesAndSortOrders() {
        val dir=Files.createTempDirectory("portals").toFile()
        try {
            val key=RequestKey(Feed.Web,"test","Latest")
            val row=Listing("Test","example.org","https://example.org/",preview="https://example.org/preview.png")
            PortalCache(dir,key).write(listOf(row))
            assertEquals(listOf(row),PortalCache(dir,key).read())
            assertTrue(PortalCache(dir,key.copy(filter="Popular")).read().isEmpty())
            assertTrue(PortalCache(dir,key.copy(term="other")).read().isEmpty())
        } finally { dir.deleteRecursively() }
    }

    @Test fun gameArtworkUsesOnlyRepoScreenshots() {
        val path="$fastlaneImages/phoneScreenshots/01.png"
        val url="https://raw.githubusercontent.com/team/game/main/$path"
        fun entry(source:String, file:String=path) = """[{"name":"01.png","path":"$file","download_url":"$source"}]"""
        assertEquals(url,screenshotUrl("Team/Game",entry(url)))
        assertNull(screenshotUrl("team/other",entry(url)))
        assertNull(screenshotUrl("team/game",entry(url.replace("raw.githubusercontent.com","example.org"))))
        assertNull(screenshotUrl("team/game",entry(url,"$fastlaneImages/icon.png")))
        assertNull(screenshotUrl("team/game","[]"))
    }

    @Test fun gameMetadataDoesNotInventSizesOrGenres() {
        assertEquals("Game",genreOf(Listing("Demo","Play a game","owner/demo")))
        assertEquals("Strategy",genreOf(Listing("Demo","tower defense","owner/demo")))
        assertEquals("1 game · All up to date",gameSummary(1,0))
        assertEquals("9 games · 1 update",gameSummary(9,1))
        assertEquals("7 games · 3 updates",gameSummary(7,3))
    }

    @Test fun gameArtResolvesInFourHundredMilliseconds() {
        assertEquals(0,artFrame(0f))
        assertEquals(3,artFrame(.399f))
        assertEquals(4,artFrame(.4f))
        assertEquals(4,artFrame(72f))
    }

    @Test fun tabOrderAndSliding() {
        assertEquals(listOf("Games","Apps","Web Apps","Reads"), Tab.entries.map { it.title })
    }

    @Test fun topicsAreSeparate() {
        val game=Json.decodeFromString<Repo>("""{"full_name":"foo/x","owner":{},"topics":["android-game"],"homepage":"https://example.org/"}""")
        assertTrue(game.game)
        assertEquals("https://example.org/",game.homepage)
        assertFalse(Repo("foo/bar",Owner(),topics=listOf("android-app")).game)
        assertTrue(Repo("foo/bar",Owner(),topics=listOf("puzzle-game")).game)
    }

    @Test fun gameTopicsAreIndependentAndDirectLinksArePreserved() {
        val queries=gameQueries("chess")
        assertEquals(3,queries.size)
        assertTrue(queries.all { it.startsWith("chess topic:") && " OR " !in it })
        assertEquals(listOf("owner/name"),gameQueries("https://github.com/owner/name"))
    }

    @Test fun emptyFirstGameQueryStillFindsApksAndExcludesSourceOnly() = runBlocking {
        val rows=mutableMapOf<String,RepoEntity>()
        val feed=GameFeed(search={ q,cached ->
            if (!cached && "topic:game " in q) listOf("test/demo","test/source").onEach {
                rows[it]=RepoEntity(it,null,2,null,null,"")
            } else emptyList()
        },lookup={ rows[it] },checkRelease={ id ->
            rows[id]=rows.getValue(id).copy(status=if(id=="test/demo") ApkStatus.HasApk else ApkStatus.NoApk)
        })
        var result=Section()
        feed.load(RequestKey(Feed.Games,"test","Popular")) { result=it }
        assertEquals(listOf("test/demo"),result.items.map { it.target })
        assertFalse(result.busy)
    }

    @Test fun rateLimitPreservesCachedGamesAndRepositoryLinks() = runBlocking {
        val row=RepoEntity("test/game",null,8,null,null,"",ApkStatus.HasApk,System.currentTimeMillis())
        val feed=GameFeed(search={ _,cached ->
            if(cached) listOf(row.id) else throw java.io.IOException("limited")
        },lookup={ row.takeIf { r -> r.id==it } },checkRelease={ fail("fresh cache") })
        val sections = mutableListOf<Section>()
        feed.load(RequestKey(Feed.Games,"","Latest")) { sections.add(it) }
        assertTrue(sections.first().items.isNotEmpty())
        assertTrue(sections.last().failed)
        assertEquals(row.id,sections.last().items.first().target)
        assertEquals(1,sections.last().items.count { it.target==row.id })
    }

    @Test fun publicHomepageOnly() {
        listOf(null,"","javascript:void(0)","https://user@example.org","https://example.org:8888",
            "http://example.org","https://localhost").forEach { assertNull(homepage(it)) }
        assertEquals("example.org",homepage("https://example.org/")?.host)
        listOf("127.0.0.1","10.1.1.1","192.168.0.1","169.254.169.254","::1","fc00::1").forEach {
            assertFalse(publicAddress(InetAddress.getByName(it)))
        }
    }

    @Test fun papersUseAbstractAndAuthors() {
        val page = parsePapers("""<feed xmlns="http://www.w3.org/2005/Atom">
            <entry><id>http://arxiv.org/abs/2601.12345v2</id><title> Test    article </title>
            <author><name>A. Writer</name></author></entry></feed>""")
        assertEquals("Test article",page.single().title)
        assertEquals("https://arxiv.org/abs/2601.12345v2",page.single().url)
        assertTrue(page.single().author.contains("A. Writer"))
        assertEquals("all:heat AND all:transfer",papers("heat transfer").queryParameter("search_query"))
    }

    @Test(expected=IllegalArgumentException::class) fun noExternalEntities() {
        parsePapers("""<!DOCTYPE feed><feed/>""")
    }

    @Test fun onlyPublicDomainBooks() {
        val page=parseBooks("""{"results":[{"id":1,"title":"A","copyright":true},
            {"id":2,"title":"B","copyright":null},
            {"id":3,"title":"C","copyright":false,"authors":[{"name":"Writer"}]}]}""")
        assertEquals("Writer",page.single().author)
        assertEquals("https://www.gutenberg.org/ebooks/3",page.single().url)
        assertEquals("false",books("abc").queryParameter("copyright"))
    }

    @Test fun cacheSurvivesRecreationAndServesStaleOnRateLimit() = runBlocking {
        val dir = Files.createTempDirectory("reads").toFile()
        var calls = 0
        val fake = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if(calls==1) 200 else 429).message("test").header("Retry-After","60")
                .body("""{"results":[{"id":4,"title":"Book","copyright":false}]}""".toResponseBody()).build()
        }.build()
        try {
            fun source() = ReadingSource(0,::books,::parseBooks,fake)
            assertEquals("Book", source().load(dir,"book").entries.single().title)
            val second = source()
            assertFalse(second.load(dir,"book").stale)
            assertEquals(1,calls)
            assertTrue(dir.walk().first { it.isFile }.setLastModified(1))
            assertTrue(second.load(dir,"book").stale)
            assertTrue(second.load(dir,"book").stale)
            assertEquals(2,calls)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun manualRefreshReplacesFreshReadingCache() = runBlocking {
        val dir = Files.createTempDirectory("reads").toFile()
        var calls = 0
        val fake = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body("""{"results":[{"id":4,"title":"Book $calls","copyright":false}]}""".toResponseBody()).build()
        }.build()
        try {
            val source = ReadingSource(0,::books,::parseBooks,fake)
            assertTrue(source.cached(dir,"book").isEmpty())
            assertEquals(0,calls)
            assertEquals("Book 1", source.load(dir,"book").entries.single().title)
            assertEquals("Book 1", source.cached(dir,"book").single().title)
            assertEquals(1,calls)
            assertEquals("Book 2", source.load(dir,"book",forceRefresh=true).entries.single().title)
            assertEquals("Book 2", source.load(dir,"book").entries.single().title)
            assertEquals(2,calls)
        } finally {
            dir.deleteRecursively()
        }
    }
}
