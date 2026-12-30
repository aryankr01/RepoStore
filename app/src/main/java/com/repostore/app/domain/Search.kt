package com.repostore.app.domain

enum class Sort(val api: String?) { Best(null), Stars("stars"), Updated("updated") }
enum class Category(val topic: String) {
    Media("media-player"), Privacy("privacy"), Tools("utilities"),
    Dev("developer-tools"), Launchers("android-launcher"), Games("android-game")
}

object Search {
    private val login = Regex("[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,37}[a-zA-Z0-9])?")
    fun candidate(input: String) = input.trim().takeIf(login::matches)
    fun owner(input: String): String? {
        val value = input.trim().trimEnd('/')
        val prefix = listOf("@", "https://github.com/", "github.com/", "user:")
            .firstOrNull { value.startsWith(it, ignoreCase = true) } ?: return null
        return candidate(value.drop(prefix.length))
    }

    private val path = Regex("""(?i)(?:https://github\.com/)?([a-z0-9_-]+)/([a-z0-9_.-]+?)(?:\.git)?(?:[/?#].*)?""")
    fun direct(input: String): String? {
        val match = path.matchEntire(input.trim().removePrefix("github.com/").removePrefix("@")) ?: return null
        val (owner, repo) = match.destructured
        if (repo == "." || repo == "..") return null
        return "$owner/$repo"
    }

    fun query(input: String, android: Boolean, category: Category? = null): String {
        val text = listOfNotNull(input.trim().ifEmpty { null }, category?.let { "topic:${it.topic}" }).joinToString(" ")
        if (!android) return text
        return listOf("android", "android-app").joinToString(" OR ") { "$text topic:$it".trim() }
    }
}
