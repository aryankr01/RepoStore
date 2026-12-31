package com.repostore.app.ui.screens

import android.os.Build
import android.os.SystemClock
import com.repostore.app.BuildConfig
import kotlinx.serialization.json.Json
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.repostore.app.AppContainer
import com.repostore.app.data.db.*
import com.repostore.app.data.repository.*
import com.repostore.app.domain.*
import com.repostore.app.install.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class Shelf { Popular, Recent, Starred }

enum class CheckStatus { Idle, Checking, Current, Available, Failed }

data class StoreState(
    val selfCheck: CheckStatus = CheckStatus.Idle,
    val updateTag: String? = null,
    val showUpdate: Boolean = false,
    val text: String = "", val focused: Boolean = false, val android: Boolean = true,
    val category: Category? = null, val sort: Sort = Sort.Best, val showAll: Boolean = false,
    val history: List<String> = emptyList(), val page: Int = 1, val more: Boolean = false,
    val repos: Map<String,RepoEntity> = emptyMap(), val ids: List<String> = emptyList(),
    val shelves: Map<Shelf,List<String>> = emptyMap(), val options: Options = Options(),
    val releases: Map<String,List<Release>> = emptyMap(), val library: List<LibraryItem> = emptyList(),
    val selected: String = "", val variant: Asset? = null, val variants: Boolean = false,
    val loading: Boolean = false, val refreshing: Boolean = false, val detailLoading: Boolean = false,
    val error: Boolean = false, val remaining: Int? = null, val blockedUntil: Long = 0,
    val lastChecked: Long? = null, val transfer: Transfer? = null
) {
    val exactLookup get() = Search.direct(text) != null || Search.owner(text) != null
    val searching get() = text.isNotBlank() || category != null
    val updates get() = library.filter { it.update }
    val latest get() = releases[selected]?.firstOrNull { r ->
        (!r.prerelease || options.pre) && r.assets.any { it.name.endsWith(".apk",true) }
    }
    val pick get() = ApkPicker.pick(latest?.assets.orEmpty(),Build.SUPPORTED_ABIS.toList())
    val chosen get() = variant?.takeIf { it in pick.candidates } ?: pick.best
    fun rows(keys: List<String>) = keys.mapNotNull { repos[it] }.filter { showAll || it.status != ApkStatus.NoApk }
}

sealed interface Action {
    data class Text(val input: String) : Action
    data class Focus(val active: Boolean) : Action
    data class Android(val active: Boolean) : Action
    data class Order(val sort: Sort) : Action
    data class Topic(val value: Category?) : Action
    data class Visible(val id: String) : Action
    data class Detail(val id: String) : Action
    data class Choose(val asset: Asset?) : Action
    data class Pref(val pref: AppPrefEntity) : Action
    data class Settings(val value: Options) : Action
    data class Open(val pkg: String) : Action
    data class Remove(val pkg: String) : Action
    data class Readme(val repo: String) : Action
    enum class Click : Action {
        Search, More, ShowAll, Retry, Variants, Install, Cancel, Permission, RetryInstall, SkipFailed,
        AutoCheck, CheckNow, HideUpdate, ViewRelease, Refresh, UpdateAll, Dismiss, Failed, Notifications
    }
}

class StoreViewModel(private val app: AppContainer) : ViewModel() {
    private val repo = app.store
    private val api = app.api
    private val current = MutableStateFlow(StoreState())
    val state = current.asStateFlow()
    private var query: Job? = null
    private var detail: Job? = null
    private var member = false
    private val checking = mutableSetOf<String>()

    private fun change(block: StoreState.() -> StoreState) = current.update { it.block() }
    private fun launch(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { change { copy(error = true) } }
    }

    init {
        launch { repo.dao.repos().collect { rows -> change { copy(repos = rows.associateBy { it.id }) } } }
        launch { repo.dao.history().collect { rows -> change { copy(history = rows.map { it.query }) } } }
        launch { repo.library.collect { change { copy(library = it) } } }
        launch { repo.releases.collect { change { copy(releases = it) } } }
        launch { repo.settings.options.collect { change { copy(options = it) } } }
        launch { api.remaining.collect { change { copy(remaining = it) } } }
        launch { app.installer.state.collect { change { copy(transfer = it) } } }
        launch {
            api.blockedUntil.collectLatest {
                change { copy(blockedUntil = it) }
                delay((it - System.currentTimeMillis()).coerceAtLeast(0))
                change { copy(blockedUntil = 0) }
            }
        }
    }

    fun enter(signedIn: Boolean) {
        member = signedIn
        search()
    }

    private var lastCheck: Long? = null
    private var selfJob: Job? = null

    private fun checkSelf(manual: Boolean) {
        if (selfJob?.isActive == true) return
        val now = SystemClock.elapsedRealtime()
        if (!manual && lastCheck?.let { now - it < 6 * 60 * 60_000L } == true) return
        change { copy(selfCheck = CheckStatus.Checking) }
        selfJob = viewModelScope.launch {
            try {
                val body = api.get("repos/${SelfUpdate.REPO}/releases/latest", force = true)
                val release = Json { ignoreUnknownKeys = true }.decodeFromString(Release.serializer(), body)
                val tag = SelfUpdate.available(release, BuildConfig.VERSION_NAME)
                val prompt = tag != null && app.updatePrefs.getString("dismissed", null) != tag
                lastCheck = now
                change {
                    copy(selfCheck = if (tag == null) CheckStatus.Current else CheckStatus.Available,
                        updateTag = tag, showUpdate = prompt)
                }
            } catch (e: CancellationException) {
                change { copy(selfCheck = CheckStatus.Idle) }
                throw e
            } catch (_: Exception) {
                change { copy(selfCheck = CheckStatus.Failed) }
            }
        }
    }

    fun leave() {
        selfJob?.cancel()
        lastCheck = null
        query?.cancel()
        detail?.cancel()
        change { StoreState(options = options, library = library, transfer = transfer,
            releases = releases, repos = repos, history = history, remaining = remaining, blockedUntil = blockedUntil) }
    }

    private fun rememberSearch() {
        val term = state.value.text.trim()
        if (term.isNotEmpty()) launch {
            repo.dao.put(SearchHistoryEntity(term,System.currentTimeMillis()))
            repo.dao.trim()
        }
    }

    private fun check(id: String) {
        if (!checking.add(id)) return
        launch {
            try { repo.classify(id) }
            finally { checking.remove(id) }
        }
    }

    private suspend fun explore(force:Boolean) = supervisorScope {
        Shelf.entries.filter { member || it != Shelf.Starred }.forEach { shelf ->
            this@supervisorScope.launch {
                for (cached in listOf(true,false)) {
                    try {
                        val ids = repo.search("topic:android-app",false,null,
                            if (shelf == Shelf.Recent) Sort.Updated else Sort.Stars,1,cached,shelf == Shelf.Starred, games=false,force=force).ids
                        change { copy(shelves = shelves + (shelf to ids)) }
                        if (shelf == Shelf.Starred) ids.forEach(::check)
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { if (!cached) change { copy(error = true) } }
                }
            }
        }
    }

    private fun search(more: Boolean = false, typing: Boolean = false, force:Boolean = false) {
        query?.cancel()
        val snapshot = state.value
        val page = if (more) snapshot.page + 1 else 1
        change { copy(loading = true, error = false, more = false, ids = if (more || force) ids else emptyList()) }
        query = launch {
            try {
                if (typing) delay(500)
                if (!snapshot.searching) explore(force)
                else for (cached in listOf(true,false)) {
                    try {
                        val result = repo.search(snapshot.text,snapshot.android,snapshot.category,snapshot.sort,page,cached,games=if (snapshot.android) false else null,force=force)
                        change { copy(ids = ((if (more) snapshot.ids else emptyList()) + result.ids).distinct(),
                            more = result.hasMore, page = page) }
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) {
                        if (!cached) change {
                            copy(error = true, more = this.more || (page > 1 && ids == snapshot.ids))
                        }
                    }
                }
            } finally { if (currentCoroutineContext().isActive) change { copy(loading = false) } }
        }
    }

    fun onAction(event: Action) {
        val s = state.value
        when (event) {
            Action.Click.AutoCheck -> checkSelf(false)
            Action.Click.CheckNow -> checkSelf(true)
            Action.Click.HideUpdate -> {
                app.updatePrefs.edit().putString("dismissed", s.updateTag).apply()
                change { copy(showUpdate = false) }
            }
            is Action.Text -> { change { copy(text = event.input,category = null) }; search(typing = true) }
            is Action.Focus -> change { copy(focused = event.active) }
            is Action.Android -> { change { copy(android = event.active) }; search() }
            is Action.Order -> { change { copy(sort = event.sort) }; search() }
            is Action.Topic -> { change { copy(category = event.value,text = "") }; search() }
            is Action.Visible -> check(event.id)
            is Action.Detail -> {
                rememberSearch()
                detail?.cancel()
                change { copy(selected = event.id, variant = null, variants = false, detailLoading = true, error = false) }
                detail = launch {
                    try {
                        val canonical = if (repo.dao.repo(event.id) == null)
                            repo.search(event.id,false,null,Sort.Best,1).ids.firstOrNull() ?: error("Repository unavailable")
                        else event.id
                        if (canonical != event.id) change { copy(selected = canonical) }
                        repo.classify(canonical,true)
                    }
                    finally { if (currentCoroutineContext().isActive) change { copy(detailLoading = false) } }
                }
            }
            is Action.Choose -> change { copy(variant = event.asset,variants = false) }
            is Action.Settings -> launch { repo.settings.save(event.value) }
            is Action.Pref -> launch { repo.dao.put(event.pref) }
            Action.Click.Search -> { rememberSearch(); if (!s.loading && (s.error || s.ids.isEmpty())) search() }
            Action.Click.More -> search(more = true)
            Action.Click.ShowAll -> change { copy(showAll = !showAll) }
            Action.Click.Retry -> search(force=true)
            Action.Click.Variants -> change { copy(variants = !variants) }
            Action.Click.Install -> {
                val release = s.latest ?: return
                app.installer.start(listOf(InstallRequest(s.selected,release,s.chosen ?: return)))
            }
            Action.Click.UpdateAll -> app.installer.start(s.updates.mapNotNull { item ->
                val release = item.latest ?: return@mapNotNull null
                val apk = ApkPicker.pick(release.assets,Build.SUPPORTED_ABIS.toList()).best ?: return@mapNotNull null
                InstallRequest(item.app.repoId,release,apk)
            })
            Action.Click.Refresh -> launch {
                change { copy(refreshing = true,error = false) }
                try { if (!repo.refreshLibrary()) change { copy(error = true) }
                    else change { copy(lastChecked = System.currentTimeMillis()) } }
                finally { change { copy(refreshing = false) } }
            }
            Action.Click.Cancel -> app.installer.cancel()
            Action.Click.RetryInstall -> app.installer.retry()
            Action.Click.SkipFailed -> app.installer.skipFailed()
            Action.Click.Dismiss -> change { copy(error = false) }
            Action.Click.Failed -> change { copy(error = true) }
            else -> Unit
        }
    }
}
