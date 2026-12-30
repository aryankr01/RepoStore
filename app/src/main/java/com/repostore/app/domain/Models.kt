package com.repostore.app.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable class Owner(@SerialName("avatar_url") val avatar: String = "")
@Serializable class License(val name: String? = null)
@Serializable class Repo(
    @SerialName("full_name") val id: String,
    val owner: Owner,
    val description: String? = null,
    @SerialName("stargazers_count") val stars: Long = 0,
    val license: License? = null,
    @SerialName("pushed_at") val pushedAt: String? = null,
    @SerialName("private") val restricted: Boolean = false,
    val topics: List<String> = emptyList(),
    val homepage: String? = null
) {
    val game get() = topics.any {
        it == "game" || it == "games" || it.endsWith("-game") || it.endsWith("-games") ||
            it in setOf("gamedev", "game-development", "game-engine", "libgdx", "godot")
    }
}
@Serializable class Results(val items: List<Repo>)
@Serializable data class Asset(
    val name: String,
    @SerialName("browser_download_url") val url: String = "",
    val size: Long = 0,
    val digest: String? = null
)
@Serializable data class Release(
    @SerialName("tag_name") val tag: String,
    val assets: List<Asset>,
    val name: String? = null,
    val body: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val prerelease: Boolean = false,
    val draft: Boolean = false
)
enum class ApkStatus { Unknown, HasApk, NoApk }
