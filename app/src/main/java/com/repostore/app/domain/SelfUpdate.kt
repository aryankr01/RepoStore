package com.repostore.app.domain

object SelfUpdate {
    const val REPO = "aryankr01/RepoStore"
    private val stable = Regex("""[vV]?[0-9]+[.][0-9]+[.][0-9]+""")

    fun available(release: Release, installed: String): String? {
        if (release.draft || release.prerelease || !stable.matches(release.tag)) return null
        if (!VersionComparator.newer(release.tag, installed)) return null
        return release.tag.takeIf {
            release.assets.any { asset -> asset.size > 0 && asset.name.endsWith(".apk", true) }
        }
    }
}
