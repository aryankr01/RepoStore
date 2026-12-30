package com.repostore.app.ui.screens

import com.repostore.app.data.db.RepoEntity
import com.repostore.app.domain.*
import kotlinx.coroutines.*

// Show known game repositories while the GitHub search gate is busy. These
// links carry no asset or version claims. Detail checks releases before install.
private val gamePicks = linkedMapOf(
    "Anuken/Mindustry" to "Mindustry",
    "00-Evan/shattered-pixel-dungeon" to "Shattered Pixel Dungeon",
    "yairm210/Unciv" to "Unciv",
    "luanti-org/luanti" to "Luanti"
)

internal fun gameQueries(term:String):List<String> {
    Search.direct(term)?.let { return listOf(it) }
    return listOf("topic:android-game", "topic:game topic:android", "topic:android-games")
        .map { "$term $it archived:false fork:false".trim() }
}

internal class GameFeed(
    private val search:suspend (query:String,cached:Boolean)->List<String>,
    private val lookup:suspend (String)->RepoEntity?,
    private val checkRelease:suspend (String)->Unit
) {
    suspend fun load(key:RequestKey, show:(Section)->Unit) {
        val queries = gameQueries(key.term)
        val direct = Search.direct(key.term)
        val picks = gamePicks.filter { (id,title) ->
            if (direct!=null) id.equals(direct,true)
            else title.contains(key.term,true) || id.contains(key.term,true)
        }
        val candidates = linkedSetOf<String>()
        val checked = mutableSetOf<String>()
        val rows = linkedMapOf<String,RepoEntity>()
        var failed = false

        fun publish(busy:Boolean) {
            val games = rows.values.filter { it.status==ApkStatus.HasApk }
            val sorted = if(key.filter=="Latest") games.sortedByDescending { it.pushedAt }
                else games.sortedByDescending { it.stars }
            val verified = sorted.map { Listing(displayName(it.id),it.description ?: it.id,it.id) }
            val links = picks.mapNotNull { (id,title) ->
                if (rows[id.lowercase()]?.status in listOf(ApkStatus.NoApk,ApkStatus.HasApk)) null
                else Listing(title,id,id)
            }
            show(Section(verified+links,busy=busy,failed=failed))
        }

        suspend fun collect(ids:List<String>) {
            for (id in ids) {
                candidates.add(id)
                lookup(id)?.let { rows[id.lowercase()]=it }
            }
        }

        // Read all available cached searches before making a network request.
        publish(true)
        collect(picks.keys.toList())
        for (q in queries) {
            try { collect(search(q,true)) }
            catch (e:CancellationException) { throw e }
            catch (_:Exception) { /* Cache miss. */ }
        }
        publish(true)
        for (q in queries) {
            currentCoroutineContext().ensureActive()
            val ids = try { search(q,false) }
            catch (e:CancellationException) { throw e }
            catch (_:Exception) { failed=true; emptyList() }
            collect(ids)
            // Bound requests per topic, reserving space for the next topic.
            val pending = (ids + candidates).distinct().filter { id ->
                val row=rows[id.lowercase()] ?: return@filter false
                id !in checked && System.currentTimeMillis()-row.checkedAt !in 0L until 86_400_000L
            }.take(6)
            for (batch in pending.chunked(3)) {
                val statuses = coroutineScope {
                    batch.map { id -> async {
                        try { checkRelease(id); true }
                        catch (e:CancellationException) { throw e }
                        catch (_:Exception) { false }
                    } }.awaitAll()
                }
                checked.addAll(batch)
                collect(batch)
                if (statuses.any { !it }) failed=true
                publish(true)
                if (statuses.none { it }) break
            }
            if (rows.values.count { it.status==ApkStatus.HasApk } >= 5) break
        }
        publish(false)
    }
}
