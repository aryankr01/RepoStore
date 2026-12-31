package com.repostore.app.domain

import org.junit.Assert.*
import org.junit.Test

class SelfUpdateTest {
    private val release = Release("v1.0.10", listOf(Asset("RepoStore.apk", size = 100)))

    @Test fun comparesNumericVersions() {
        assertEquals("v1.0.10", SelfUpdate.available(release, "1.0.9"))
        assertNull(SelfUpdate.available(release, "1.0.10"))
        assertNull(SelfUpdate.available(release, "1.1.0"))
    }

    @Test fun ignoresUnpublishedAndPreviewBuilds() {
        assertNull(SelfUpdate.available(release.copy(draft = true), "1.0.1"))
        assertNull(SelfUpdate.available(release.copy(prerelease = true), "1.0.1"))
        for (tag in listOf("v2.0.0-beta", "latest", "v2.0.0/path"))
            assertNull(SelfUpdate.available(release.copy(tag = tag), "1.0.1"))
    }

    @Test fun requiresPublishedApk() {
        for (asset in listOf(Asset("app.apk"), Asset("app.apk.sha256", size = 80)))
            assertNull(SelfUpdate.available(release.copy(assets = listOf(asset)), "1.0.1"))
    }
}
