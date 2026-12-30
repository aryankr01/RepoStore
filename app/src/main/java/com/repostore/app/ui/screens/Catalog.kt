package com.repostore.app.ui.screens

import com.repostore.app.data.reading.*
import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.repostore.app.AppContainer
import com.repostore.app.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal enum class Feed(val title:String) {
    Games("Games"), Web("Web Apps"), Papers("Papers"), Books("Books")
}

@kotlinx.serialization.Serializable
internal data class Listing(val title:String, val subtitle:String, val target:String,
    val preview:String?=null, val icon:String?=null, val avatar:String?=null)
internal data class Section(val items:List<Listing> = emptyList(), val busy:Boolean=true,
    val failed:Boolean=false)

internal data class RequestKey(val feed:Feed, val term:String, val filter:String)

internal fun defaultRequest(feed:Feed) = RequestKey(feed,"",
    if (feed==Feed.Web || feed==Feed.Games) "Popular" else "")

private fun List<Reading>.listings() = map { Listing(it.title,it.author,it.url) }

// The Apps back stack entry retains these results across tab changes.
internal class Catalog : ViewModel() {
    private val active = mutableMapOf<Feed,RequestKey>()
    private val jobs = mutableMapOf<Feed,Job>()
    private val results = MutableStateFlow<Map<Feed,Section>>(emptyMap())
    val sections = results.asStateFlow()

    private var warmed = false

    fun warm(cache:File) {
        if (warmed) return
        warmed = true
        // Read local snapshots only. Never compete with the first tab for network quota.
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                mapOf(
                    Feed.Web to PortalCache(cache,defaultRequest(Feed.Web)).read(),
                    Feed.Papers to paperSource.cached(cache,"").listings(),
                    Feed.Books to bookSource.cached(cache,"").listings()
                )
            }
            results.update { current ->
                current + saved.filter { (feed,items) -> feed !in active && items.isNotEmpty() }
                    .mapValues { Section(it.value) }
            }
        }
    }

    fun load(app:AppContainer, cache:File, key:RequestKey, retry:Boolean=false) {
        val feed = key.feed
        if (!retry && active[feed] == key) return
        jobs[feed]?.cancel()
        val keepResults = (active[feed] ?: defaultRequest(feed)) == key
        active[feed] = key
        fun publish(section:Section) { results.update { it + (feed to section) } }
        val previous = results.value[feed]?.takeIf { keepResults }
        publish(previous?.copy(busy=true,failed=false) ?: Section())
        jobs[feed] = viewModelScope.launch {
            if (key.term.isNotEmpty() && !retry) delay(600)
            try {
                when (feed) {
                    Feed.Games -> games(app,key,::publish)
                    Feed.Web -> WebApps.load(app,cache,key,::publish)
                    Feed.Papers, Feed.Books -> {
                        val source = if(feed==Feed.Papers) paperSource else bookSource
                        val page = source.load(cache,key.term,forceRefresh=retry)
                        publish(Section(page.entries.listings(),failed=page.stale))
                    }
                }
                ensureActive()
                publish(results.value.getValue(feed).copy(busy=false))
            } catch (e:CancellationException) { throw e }
            catch (_:Exception) {
                ensureActive()
                publish(results.value.getValue(feed).copy(busy=false,failed=true))
            }
        }
    }

    private suspend fun games(app:AppContainer,key:RequestKey,show:(Section)->Unit) {
        val repo = app.store
        val sort = if (key.filter=="Latest") Sort.Updated else Sort.Stars
        GameFeed(
            search = { query, cached ->
                // Each topic query already restricts results to games. Some
                // GitHub responses omit topics, so only recheck direct links.
                val direct = Search.direct(query) != null
                repo.search(query,false,null,sort,1,cached=cached,
                    games=if (direct) true else null).ids
            },
            lookup = { repo.dao.repo(it) },
            checkRelease = { repo.classify(it) }
        ).load(key,show)
    }
}
