package com.repostore.app.data.repository

import android.content.Context
import android.os.Build
import com.repostore.app.data.api.GitHubApi
import com.repostore.app.data.db.*
import com.repostore.app.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class LibraryItem(val app: InstalledAppEntity, val version: String, val pref: AppPrefEntity,
                       val latest: Release?, val update: Boolean)

data class RepoPage(val ids: List<String>, val hasMore: Boolean)

class StoreRepository(private val context: Context, private val api: GitHubApi,
                      val dao: StoreDao, val settings: Settings) {
    private val json = Json { ignoreUnknownKeys = true }
    private val slots = Semaphore(3)
    private val locks = Array(32) { Mutex() }
    private val changes = MutableStateFlow(0)
    fun rescan() { changes.update { it + 1 } }

    suspend fun search(text: String, android: Boolean, category: Category?, sort: Sort,
                       page: Int, cached: Boolean = false, starred: Boolean = false, games: Boolean? = null, force:Boolean = false): RepoPage {
        val direct = Search.direct(text)
        val owner = Search.owner(text)
        val result = when {
            starred -> api.get("user/starred",mapOf("per_page" to "20"),cached)
            owner != null -> api.get("users/$owner/repos", mapOf(
                "type" to "owner", "sort" to "updated", "per_page" to "20", "page" to page.toString()
            ), cached)
            direct != null -> api.get("repos/$direct",cachedOnly = cached)
            else -> api.get("search/repositories", buildMap {
                put("q",Search.query(text,android,category))
                sort.api?.let { put("sort",it) }
                put("per_page","20")
                put("page",page.toString())
            },cached,force=force)
        }
        val (rows, hasMore) = withContext(Dispatchers.Default) {
            val repos: List<Repo> = when {
                starred || owner != null -> json.decodeFromString(result)
                direct != null -> listOf(json.decodeFromString<Repo>(result))
                else -> json.decodeFromString<Results>(result).items
            }
            repos.filter { !it.restricted && (direct != null || owner != null || games == null || it.game == games) }.map {
                RepoEntity(it.id,it.description,it.stars,it.license?.name,it.pushedAt,it.owner.avatar)
            } to (direct == null && !starred && repos.size == 20 && page < 50)
        }
        dao.merge(rows)
        return RepoPage(rows.map { it.id },hasMore)
    }

    suspend fun classify(id: String, refresh: Boolean = false) {
        require(Search.direct(id) == id)
        locks[id.hashCode().mod(locks.size)].withLock {
            val row = dao.repo(id) ?: return
            if (!refresh && System.currentTimeMillis() - row.checkedAt in 0L until 86_400_000) return
            slots.withPermit {
                val body = api.get("repos/$id/releases",mapOf("per_page" to "5"))
                val releases = withContext(Dispatchers.Default) {
                    json.decodeFromString<List<Release>>(body).filterNot { it.draft }
                }
                dao.classify(id, releases.map {
                    ReleaseEntity(id,it.tag,it.name,it.body,it.publishedAt,it.prerelease,json.encodeToString(it.assets))
                },releases.any { r -> r.assets.any { it.name.endsWith(".apk",true) } })
            }
        }
    }

    val releases = dao.releases().map { rows ->
        rows.groupBy({it.repoId},{it.release()})
    }.flowOn(Dispatchers.Default)

    fun latest(rows: List<Release>?, pre: Boolean) = rows?.firstOrNull {
        (pre || !it.prerelease) && it.assets.any { asset -> asset.name.endsWith(".apk",true) }
    }

    val library = combine(dao.installed(),dao.prefs(),releases,settings.options,changes) { apps,prefs,all,opts,_ ->
        apps.mapNotNull { app ->
            val info = runCatching { context.packageManager.getPackageInfo(app.packageName,0) }
                .getOrNull() ?: return@mapNotNull null
            val version = info.versionName ?: app.installedTag
            val pref = prefs.find { it.repoId == app.repoId } ?: AppPrefEntity(app.repoId)
            val release = latest(all[app.repoId],opts.pre)
            val update = release != null && ApkPicker.pick(release.assets,Build.SUPPORTED_ABIS.toList()).best != null &&
                UpdateChecker.available(version,release.tag,pref.skipped,pref.ignored,release.prerelease,opts.pre)
            LibraryItem(app,version,pref,release,update)
        }
    }.flowOn(Dispatchers.IO)

    suspend fun refreshLibrary(): Boolean {
        var success = true
        for (item in library.first().filterNot { it.pref.ignored }) {
            try { classify(item.app.repoId,true) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { success = false }
        }
        return success
    }
}
