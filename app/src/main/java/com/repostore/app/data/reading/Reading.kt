package com.repostore.app.data.reading

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.w3c.dom.Element
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

internal data class Reading(val title:String, val author:String, val url:String)
internal data class Page(val entries:List<Reading>, val stale:Boolean=false)

internal fun papers(term:String):HttpUrl {
    val words = Regex("""[\p{L}\p{N}-]+""").findAll(term).map { "all:"+it.value }.take(10).toList()
    val query = if(words.isEmpty()) "cat:cs.*" else words.joinToString(" AND ")
    return "https://export.arxiv.org/api/query".toHttpUrl().newBuilder()
        .addQueryParameter("search_query",query).addQueryParameter("max_results","12")
        .addQueryParameter("sortBy",if(words.isEmpty()) "submittedDate" else "relevance")
        .addQueryParameter("sortOrder","descending").build()
}

internal fun parsePapers(xml:String):List<Reading> {
    require("<!DOCTYPE" !in xml && "<!ENTITY" !in xml)
    val builder = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        isExpandEntityReferences = false
    }.newDocumentBuilder()
    val root = builder.parse(xml.byteInputStream()).documentElement
    require(root.localName=="feed")
    fun Element.fields(tag:String):List<String> {
        val nodes = getElementsByTagNameNS("http://www.w3.org/2005/Atom",tag)
        return List(nodes.length) { nodes.item(it).textContent.trim().replace(Regex("\\s+")," ") }
    }
    val entries = root.getElementsByTagNameNS("http://www.w3.org/2005/Atom","entry")
    return (0 until entries.length).mapNotNull { i ->
        val item = entries.item(i) as Element
        val id = item.fields("id").firstOrNull() ?: return@mapNotNull null
        require("/api/errors" !in id)
        val path = id.substringAfter("arxiv.org/abs/","")
        if (!Regex("""(?:[a-zA-Z.-]+/\d{7}|\d{4}\.\d{4,5})(?:v\d+)?""").matches(path)) return@mapNotNull null
        val title = item.fields("title").firstOrNull() ?: return@mapNotNull null
        val authors = item.fields("name").joinToString(limit=3,truncated="et al.")
        Reading(title,"arXiv · $authors","https://arxiv.org/abs/$path")
    }.distinctBy { it.url }
}

private const val DAY = 86_400_000L
private val http = OkHttpClient.Builder().followRedirects(false).retryOnConnectionFailure(false)
    .callTimeout(20,java.util.concurrent.TimeUnit.SECONDS).build()

// One gate per provider across all navigation entries. The mutex covers the
// entire response, including cancellation, so requests can never overlap.
internal class ReadingSource(private val spacing:Long, private val url:(String)->HttpUrl,
    private val parse:(String)->List<Reading>, private val client:OkHttpClient = http) {
    private val gate = Mutex()
    private var next = 0L

    private fun cacheFile(cache:File,endpoint:HttpUrl):File {
        val key = MessageDigest.getInstance("SHA-256").digest(endpoint.toString().toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(File(cache,endpoint.host),key)
    }

    suspend fun cached(cache:File,term:String):List<Reading> = withContext(Dispatchers.IO) {
        val file=cacheFile(cache,url(term))
        if (!file.exists()) emptyList() else runCatching { parse(file.readText()) }.getOrDefault(emptyList())
    }

    suspend fun load(cache:File,term:String,forceRefresh:Boolean=false):Page = withContext(Dispatchers.IO) {
        gate.withLock {
            val endpoint = url(term)
            val file = cacheFile(cache,endpoint)
            val dir = requireNotNull(file.parentFile).apply { mkdirs() }
            val cached = runCatching { parse(file.readText()) }.getOrNull()
            val now = System.currentTimeMillis()
            if (!forceRefresh && cached!=null && now-file.lastModified() in 0 until DAY) return@withLock Page(cached)
            try {
                if (next-now > spacing) throw IOException("Cooling down")
                delay((next-now).coerceAtLeast(0))
                ensureActive()
                val req = Request.Builder().url(endpoint).header("User-Agent","RepoStore/2.0 (Android)").build()
                next = System.currentTimeMillis()+spacing
                client.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        if(response.code==429 || response.code==503) {
                            val retry = response.header("Retry-After")
                            val time = System.currentTimeMillis()
                            val until = retry?.toLongOrNull()?.let { time+1000*it }
                                ?: runCatching { ZonedDateTime.parse(retry,DateTimeFormatter.RFC_1123_DATE_TIME)
                                    .toInstant().toEpochMilli() }.getOrNull() ?: (time+60_000)
                            next = maxOf(next,until)
                        }
                        throw IOException("Reading service unavailable")
                    }
                    val data = response.peekBody(2_000_001).string()
                    require(data.length<=2_000_000)
                    val entries = parse(data)
                    runCatching {
                        file.writeText(data)
                        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(24)?.forEach { it.delete() }
                    }
                    Page(entries)
                }
            } catch (e:CancellationException) { throw e }
            catch (e:Exception) { if(cached==null) throw e else Page(cached,true) }
        }
    }
}

internal val paperSource = ReadingSource(3100,::papers,::parsePapers)
