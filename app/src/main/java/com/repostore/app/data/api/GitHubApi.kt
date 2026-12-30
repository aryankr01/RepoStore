package com.repostore.app.data.api

import com.repostore.app.auth.*
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.*
import okhttp3.*
import java.io.IOException
import kotlin.coroutines.resumeWithException
import com.repostore.app.data.db.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.time.*
import java.time.format.DateTimeFormatter

class GitHubApi(private val http: OkHttpClient, private val clientId: String,
    private val dao: StoreDao, private val tokens: TokenStore) {
    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun execute(request: Request, cached: EtagEntity? = null, observe: (Response) -> Unit = {}): String = suspendCancellableCoroutine { continuation ->
        val call = http.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }
            override fun onResponse(call: Call, response: Response) {
                continuation.resumeWith(runCatching {
                    response.use {
                        if (!continuation.isActive) throw CancellationException()
                        observe(it)
                        if (it.code == 401) {
                            unauthorized.value = true
                            throw LoginFailure(Problem.UNAUTHORIZED)
                        }
                        if (it.code == 304 && cached != null) return@use cached.body
                        if (!it.isSuccessful) throw LoginFailure(Problem.SERVICE)
                        it.body?.string() ?: throw LoginFailure(Problem.SERVICE)
                    }
                })
            }
        })
    }

    private suspend fun post(path: String, fields: FormBody.Builder): String =
        execute(Request.Builder().url("https://github.com/login/$path")
            .header("Accept", "application/json")
            .post(fields.add("client_id", clientId).build()).build())

    suspend fun start(): DeviceChallenge {
        val obj = json.parseToJsonElement(post("device/code", FormBody.Builder())).jsonObject
        if ("error" in obj) throw LoginFailure(Problem.CONFIGURATION)
        val challenge = json.decodeFromJsonElement<DeviceChallenge>(obj)
        if (challenge.verificationUri != "https://github.com/login/device")
            throw LoginFailure(Problem.SERVICE)
        return challenge
    }

    suspend fun poll(code: String): PollReply = json.decodeFromString(
        post("oauth/access_token", FormBody.Builder()
            .add("device_code", code)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code"))
    )

    suspend fun user(token: String): Profile = json.decodeFromString(
        execute(Request.Builder().url("https://api.github.com/user")
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28").build(), observe = ::headers)
    )

    val unauthorized = MutableStateFlow(false)
    val remaining = MutableStateFlow<Int?>(null)
    val blockedUntil = MutableStateFlow(0L)
    private val searchGate = Mutex()
    private val cacheLock = Mutex()
    @Volatile private var generation = 0L
    private var nextSearch = 0L
    private val clock get() = System.currentTimeMillis()

    private fun headers(response: Response) {
        val left = response.header("X-RateLimit-Remaining")?.toIntOrNull()
        if (response.header("X-RateLimit-Resource") != "search" && left != null) remaining.value = left
        if (response.code == 403 || response.code == 429 || left == 0) {
            val retry = response.header("Retry-After")
            val until = retry?.toLongOrNull()?.let { clock + it * 1000 }
                ?: runCatching { ZonedDateTime.parse(retry, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()
                ?: response.header("X-RateLimit-Reset")?.toLongOrNull()?.times(1000)
                ?: (clock + 60_000)
            blockedUntil.update { maxOf(it, until, clock + 1000) }
        }
    }

    suspend fun reset() = cacheLock.withLock {
        generation++
        dao.clear()
        unauthorized.value = false
        remaining.value = null
        blockedUntil.value = 0
    }

    suspend fun get(path: String, params: Map<String,String> = emptyMap(), cachedOnly: Boolean = false,
                    force: Boolean = false): String {
        val url = "https://api.github.com/$path".toHttpUrl().newBuilder().apply {
            params.forEach { (key,value) -> addQueryParameter(key,value) }
        }.build()
        val active = generation
        val key = url.toString()
        val cached = dao.cached(key)
        val search = path == "search/repositories"
        if (cachedOnly) return cached?.body ?: throw IOException()
        if (search && !force && cached != null && clock - cached.time in 0L until 600_000) return cached.body
        if (unauthorized.value) throw LoginFailure(Problem.UNAUTHORIZED)
        val token = withContext(Dispatchers.IO) { tokens.read() }
        if (search) searchGate.withLock {
            delay((nextSearch - clock).coerceAtLeast(0))
            nextSearch = clock + if (token == null) 6100 else 2100
        }
        if (active != generation) throw CancellationException()
        if (blockedUntil.value > clock) throw IOException()
        val req = Request.Builder().url(url)
            .header("Accept","application/vnd.github+json")
            .header("X-GitHub-Api-Version","2022-11-28")
            .apply {
                if (token != null) header("Authorization","Bearer $token")
                cached?.etag?.let { header("If-None-Match",it) }
            }.build()
        var etag: String? = null
        val body = execute(req,cached) {
            headers(it)
            etag = it.header("ETag") ?: cached?.etag?.takeIf { _ -> it.code == 304 }
        }
        cacheLock.withLock {
            if (active != generation) throw CancellationException()
            if (body.toByteArray().size < 1_500_000) dao.put(EtagEntity(key,etag,body,clock))
        }
        return body
    }
}
