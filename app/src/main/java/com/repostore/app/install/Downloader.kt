package com.repostore.app.install

import com.repostore.app.domain.Asset
import kotlinx.coroutines.*
import okhttp3.*
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resumeWithException

class Mismatch : IOException()
class MissingHash : IOException()
class NoSpace : IOException()

class Downloader {
    private val http = OkHttpClient.Builder().followSslRedirects(false).build()

    private suspend fun <T> fetch(asset: Asset, read: (ResponseBody, () -> Boolean) -> T): T =
        suspendCancellableCoroutine { cont ->
            val req = Request.Builder().url(asset.url).build()
            require(req.url.isHttps && req.url.host == "github.com")
            val call = http.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
                override fun onResponse(call: Call, response: Response) {
                    cont.resumeWith(runCatching {
                        response.use {
                            if (!it.isSuccessful || !it.request.url.isHttps) throw IOException()
                            read(it.body ?: throw IOException()) { cont.isActive }
                        }
                    })
                }
            })
        }

    suspend fun download(apk: Asset, file: File, progress: (Long,Long,Long) -> Unit): String =
        fetch(apk) { body, active ->
            val digest = MessageDigest.getInstance("SHA-256")
            val total = body.contentLength().takeIf { it > 0 } ?: apk.size
            if (file.parentFile!!.usableSpace < total) throw NoSpace()
            val start = System.nanoTime()
            var bytes = 0L
            var previous = 0L
            val buffer = ByteArray(65536)
            val input = body.byteStream()
            file.outputStream().use { out ->
                while (active()) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer,0,n)
                    digest.update(buffer,0,n)
                    bytes += n
                    val ms = (System.nanoTime() - start) / 1_000_000
                    if (ms - previous >= 150 || bytes == total) {
                        previous = ms
                        progress(bytes,total,bytes * 1000 / ms.coerceAtLeast(1))
                    }
                }
            }
            if (bytes == 0L || (total > 0 && bytes != total)) throw IOException()
            digest.digest().joinToString("") { "%02x".format(it) }
        }

    suspend fun verify(apk: Asset, assets: List<Asset>, hash: String): Boolean {
        val digest = apk.digest?.takeIf { it.startsWith("sha256:",true) }?.substringAfter(':')
        if (digest != null && !hash.equals(digest,true)) throw Mismatch()
        val sum = Verifier.checksum(assets,apk.name) ?: return digest != null
        val text = fetch(sum) { body,_ ->
            val source = body.source()
            if (source.request(2_000_001)) throw MissingHash()
            source.readUtf8()
        }
        val expected = Verifier.expected(text,apk.name,sum.name.startsWith(apk.name,true)) ?: throw MissingHash()
        if (!hash.equals(expected,true)) throw Mismatch()
        return true
    }
}
