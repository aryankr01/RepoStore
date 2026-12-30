package com.repostore.app.ui.screens

import android.graphics.*
import com.repostore.app.data.api.GitHubApi
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

internal const val fastlaneImages = "fastlane/metadata/android/en-US/images"
internal fun screenshotUrl(repo:String, listing:String):String? {
    val files = Json.parseToJsonElement(listing).jsonArray.map { it.jsonObject }
    return files.sortedBy { it["name"]?.jsonPrimitive?.content }.firstNotNullOfOrNull { item ->
        val path = item["path"]?.jsonPrimitive?.content ?: return@firstNotNullOfOrNull null
        val name = path.substringAfterLast('/')
        val folder = path.substringBeforeLast('/')
        if (folder !in listOf("$fastlaneImages/phoneScreenshots","$fastlaneImages/sevenInchScreenshots",
                "$fastlaneImages/tenInchScreenshots","$fastlaneImages/screenshots") &&
            !(folder==fastlaneImages && name.contains("screenshot",true))) return@firstNotNullOfOrNull null
        if (name.substringAfterLast('.').lowercase() !in setOf("png","jpg","jpeg","webp")) return@firstNotNullOfOrNull null
        val url = item["download_url"]?.jsonPrimitive?.content?.toHttpUrlOrNull() ?: return@firstNotNullOfOrNull null
        url.toString().takeIf {
            url.isHttps && url.host=="raw.githubusercontent.com" && url.port==443 &&
                url.pathSegments.take(2).joinToString("/").equals(repo,true) &&
                url.pathSegments.takeLast(path.split('/').size).joinToString("/")==path
        }
    }
}

private val rawImages by lazy {
    OkHttpClient.Builder().followRedirects(false).callTimeout(10,TimeUnit.SECONDS).build()
}

private suspend fun download(repo:String,api:GitHubApi):Bitmap? {
    val root = "repos/$repo/contents/$fastlaneImages"
    val listing = api.get(root)
    val folders = Json.parseToJsonElement(listing).jsonArray.map { it.jsonObject["name"]?.jsonPrimitive?.content }
    val url = listOf("phoneScreenshots","sevenInchScreenshots","tenInchScreenshots","screenshots")
        .filter { it in folders }.firstNotNullOfOrNull { screenshotUrl(repo,api.get("$root/$it")) }
        ?: screenshotUrl(repo,listing) ?: return null
    currentCoroutineContext().ensureActive()
    val bytes = rawImages.newCall(Request.Builder().url(url).build()).execute().use {
        if (!it.isSuccessful) return null
        it.peekBody(8_000_001).bytes().takeIf { data -> data.size<=8_000_000 } ?: return null
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds=true }
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
    val w = options.outWidth
    val h = options.outHeight
    if (w !in 1..16384 || h !in 1..16384 || w.toLong()*h>60_000_000L) return null
    options.inJustDecodeBounds=false
    options.inSampleSize=Integer.highestOneBit(maxOf(1,minOf(w/120,h/75)))
    val image = BitmapFactory.decodeByteArray(bytes,0,bytes.size,options) ?: return null
    val scale = maxOf(120f/image.width,75f/image.height)
    val x = (120-image.width*scale)/2
    val y = (75-image.height*scale)/2
    return Bitmap.createBitmap(120,75,Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawBitmap(image,null,RectF(x,y,120-x,75-y),Paint(Paint.FILTER_BITMAP_FLAG))
    }
}

// Store only small cropped images. A brief negative cache avoids repeating missing-folder requests.
internal suspend fun gameScreenshot(repo:String,api:GitHubApi,cache:File):Bitmap? = withContext(Dispatchers.IO) {
    if (!Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+").matches(repo) ||
        repo.split('/').any { it=="." || it==".." }) return@withContext null
    val dir = File(cache,"game-art").apply { mkdirs() }
    val file = File(dir,repo.replace('/','@'))
    val cached = if (file.length()>0) BitmapFactory.decodeFile(file.path) else null
    if (file.exists() && System.currentTimeMillis()-file.lastModified() in
        0L until (if(cached!=null) 86_400_000L else 900_000L)) return@withContext cached
    try {
        val image = download(repo,api)
        ensureActive()
        if (image==null && cached!=null) return@withContext cached
        file.outputStream().use { image?.compress(Bitmap.CompressFormat.PNG,100,it) }
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(32)?.forEach { it.delete() }
        image
    } catch (e:CancellationException) { throw e }
    catch (_:Exception) {
        if(cached==null) runCatching { file.createNewFile() }
        cached
    }
}
