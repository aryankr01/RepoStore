package com.repostore.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import com.repostore.app.AppContainer
import com.repostore.app.domain.Results
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.serialization.encodeToString
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

// Session-less Custom Tabs launch. Prefer Chrome, then let Android choose a browser.
internal fun openPage(context:Context, url:String) {
    val page = url.toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return
    val intent = Intent(Intent.ACTION_VIEW,Uri.parse(page.toString())).putExtras(Bundle().apply {
        putBinder("android.support.customtabs.extra.SESSION",null)
    })
    try {
        try { context.startActivity(intent.setPackage("com.android.chrome")) }
        catch (_:ActivityNotFoundException) { context.startActivity(intent.setPackage(null)) }
    } catch (_:ActivityNotFoundException) {
        Toast.makeText(context,"No browser available",Toast.LENGTH_SHORT).show()
    }
}

internal fun publicAddress(ip:InetAddress):Boolean {
    if (ip.isLoopbackAddress || ip.isAnyLocalAddress || ip.isLinkLocalAddress ||
        ip.isSiteLocalAddress || ip.isMulticastAddress) return false
    val bytes = ip.address
    val first = bytes[0].toInt() and 255
    val second = bytes[1].toInt() and 255
    return if (bytes.size==16) first in 32..63
        else first in 1..223 && !(first==100 && second in 64..127) &&
            !(first==198 && second in 18..19)
}

internal fun homepage(value:String?):HttpUrl? = value?.trim()?.toHttpUrlOrNull()?.takeIf {
    it.isHttps && it.port==443 && it.username.isEmpty() && it.password.isEmpty() &&
        '.' in it.host && !it.host.endsWith(".local") && it.host!="github.com"
}

private val metadataTag = Regex("""<(?:meta|link)\s+[^>]{1,4096}>""",RegexOption.IGNORE_CASE)
private val attribute = Regex("""([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")

internal fun portalMetadata(row:Listing, base:HttpUrl, html:String):Listing {
    var preview:String? = null
    var icon:String? = null
    for (tag in metadataTag.findAll(html)) {
        val attrs = attribute.findAll(tag.value).associate { match ->
            match.groupValues[1].lowercase() to match.groupValues.drop(2).firstOrNull { it.isNotBlank() }
        }
        fun resolve(value:String?):String? = value?.replace("&amp;","&")?.let {
            homepage(base.resolve(it)?.toString())?.toString()
        }
        when ((attrs["property"] ?: attrs["name"])?.lowercase()) {
            "og:image","og:image:secure_url","twitter:image","twitter:image:src" ->
                if (preview==null) preview=resolve(attrs["content"])
        }
        val rel = attrs["rel"]?.lowercase().orEmpty()
        if (rel=="apple-touch-icon" || (icon==null && "icon" in rel.split(' '))) {
            val candidate=resolve(attrs["href"])
            if (candidate!=null && !candidate.substringBefore('?').endsWith(".svg",true)) icon=candidate
        }
    }
    return row.copy(preview=preview,icon=icon)
}

internal class PortalCache(cache:File,key:RequestKey) {
    private val dir=File(cache,"portals")
    private val digest=MessageDigest.getInstance("SHA-256")
        .digest((key.filter+"\n"+key.term).toByteArray()).joinToString("") { "%02x".format(it) }
    private val file=File(dir,digest)
    fun read():List<Listing> = runCatching {
        Json.decodeFromString<List<Listing>>(file.readText()).filter { homepage(it.target)!=null }
    }.getOrDefault(emptyList())
    fun write(rows:List<Listing>) {
        dir.mkdirs()
        val tmp=File.createTempFile("pending",null,dir)
        try {
            tmp.writeText(Json.encodeToString(rows))
            if (tmp.renameTo(file)) dir.listFiles()?.filter { it.name.length==64 }
                ?.sortedByDescending { it.lastModified() }?.drop(24)?.forEach { it.delete() }
        } finally { tmp.delete() }
    }
}

internal object WebApps {
    private val json = Json { ignoreUnknownKeys=true }
    private val slots = Semaphore(3)
    // No session headers, cookies or automatic redirects on third-party requests.
    private val client = OkHttpClient.Builder().followRedirects(false)
        .dns(object:Dns {
            override fun lookup(hostname:String) = Dns.SYSTEM.lookup(hostname).filter(::publicAddress)
                .ifEmpty { throw UnknownHostException() }
        }).callTimeout(5,TimeUnit.SECONDS).build()
    private val verified = object:LinkedHashMap<HttpUrl,Pair<Long,Listing>>() {
        override fun removeEldestEntry(eldest:MutableMap.MutableEntry<HttpUrl,Pair<Long,Listing>>?) = size>100
    }

    @Volatile private var images:coil.ImageLoader? = null
    fun images(context:Context):coil.ImageLoader = images ?: synchronized(this) {
        images ?: coil.ImageLoader.Builder(context.applicationContext).okHttpClient(client)
            .diskCache { coil.disk.DiskCache.Builder().directory(File(context.cacheDir,"portal-images"))
                .maxSizeBytes(24L*1024*1024).build() }.build().also { images=it }
    }

    private suspend fun live(item:Listing):Listing? = slots.withPermit {
        val start=homepage(item.target) ?: return@withPermit null
        val last=synchronized(verified) { verified[start] }
        if(last!=null && System.currentTimeMillis()-last.first in 0 until 3_600_000L)
            return@withPermit item.copy(preview=last.second.preview,icon=last.second.icon)
        var url=start
        repeat(5) {
            currentCoroutineContext().ensureActive()
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val html=response.peekBody(96L*1024).string().substringBefore("</head>")
                        val result=portalMetadata(item,url,html)
                        synchronized(verified) { verified[start]=System.currentTimeMillis() to result }
                        return@withPermit result
                    }
                    response.isRedirect -> {
                        val redirect=response.header("Location") ?: return@withPermit null
                        url=homepage(url.resolve(redirect)?.toString()) ?: return@withPermit null
                    }
                    else -> return@withPermit null
                }
            }
        }
        null
    }

    suspend fun load(app:AppContainer,cache:File,key:RequestKey,show:(Section)->Unit) = coroutineScope {
        val snapshot=PortalCache(cache,key)
        val saved=withContext(Dispatchers.IO) { snapshot.read() }
        if(saved.isNotEmpty()) show(Section(saved))
        val topic = if(key.term.isEmpty()) "topic:web-app" else key.term
        val params = mapOf("q" to "$topic archived:false", "sort" to
            if(key.filter=="Latest") "updated" else "stars","per_page" to "30")
        val raw=app.api.get("search/repositories",params)
        val candidates=withContext(Dispatchers.Default) {
            json.decodeFromString<Results>(raw).items.filterNot { it.restricted }.mapNotNull { repo ->
                val page=homepage(repo.homepage) ?: return@mapNotNull null
                val avatar=repo.owner.avatar.takeIf { homepage(it)?.host=="avatars.githubusercontent.com" }
                val description=repo.description?.trim()?.takeIf { it.isNotBlank() } ?: page.host
                Listing(displayName(repo.id),description,page.toString(),avatar=avatar)
            }.distinctBy { it.target }.take(16)
        }
        val checks=candidates.map { item -> async(Dispatchers.IO) {
            try { live(item) } catch (_:IOException) { null }
        } }
        val found=mutableListOf<Listing>()
        for(check in checks) {
            val row=check.await() ?: continue
            found+=row
            if(saved.isEmpty()) show(Section(found.toList()))
        }
        val failed=found.isEmpty() && candidates.isNotEmpty()
        if(!failed) withContext(Dispatchers.IO) {
            try { snapshot.write(found) } catch (_:IOException) { /* The live feed remains usable. */ }
        }
        show(Section(if(failed) saved else found.toList(),busy=false,failed=failed))
    }
}
