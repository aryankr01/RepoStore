package com.repostore.app.domain

import com.repostore.app.install.Verifier
import org.junit.Assert.*
import org.junit.Test

class ApkPickerTest {
    private fun pick(vararg names: String, abi: String = "arm64-v8a") =
        ApkPicker.pick(names.map { Asset(it) },listOf(abi))
    @Test fun mixedCase() = assertEquals("arm64-v8a",pick("Test.ARM64-V8A.APK").abi)
    @Test fun noApk() = assertNull(pick("a.aab","a.apk.sha256").best)
    @Test fun wrongArch() = assertNull(pick("app-x86_64.apk",abi="x86").best)
    @Test fun x86() = assertEquals("x86",pick("app-x86_64.apk","app.x86.apk",abi="x86").abi)
    @Test fun x64() = assertEquals("x86_64",pick("app-x86-64.apk",abi="x86_64").abi)
    @Test fun legacyArm() = assertEquals("armeabi-v7a",pick("app-armeabi_v7a.apk",abi="armeabi-v7a").abi)
    @Test fun plain() = assertEquals("universal",pick("v1.3.apk").abi)
    @Test fun universal() = assertEquals("universal.apk",pick("x86.apk","universal.apk").best?.name)
    @Test fun avoidDebug() = assertEquals("release.apk",pick("arm64-debug.apk","release.apk").best?.name)
    @Test fun avoidUnsigned() = assertEquals("app.apk",pick("arm64-unsigned.apk","app.apk").best?.name)
    @Test fun onlyDebug() = assertEquals("debug.apk",pick("debug.apk").best?.name)
    @Test fun orderedAbis() {
        val result = ApkPicker.pick(listOf("a.apk","armv7.apk","arm64.apk").map { Asset(it) },
            listOf("arm64-v8a","armeabi-v7a"))
        assertEquals("arm64.apk",result.best?.name)
        assertEquals(3,result.candidates.size)
    }
}

class VersionTest {
    @Test fun prefixAndMetadata() = assertFalse(VersionComparator.newer("v1.2.0+123","1.2+4"))
    @Test fun numeric() = assertTrue(VersionComparator.newer("V1.10","1.9.9"))
    @Test fun rc() = assertTrue(VersionComparator.newer("v1.0-rc.10","1.0-rc.9"))
    @Test fun stableWins() = assertTrue(VersionComparator.newer("v2.1","2.1-beta2"))
    @Test fun noDowngrade() = assertFalse(VersionComparator.newer("1.2.0-rc1","1.2"))
    @Test fun invalid() = assertFalse(VersionComparator.newer("nightly","1.0"))
    @Test fun numericPre() = assertFalse(VersionComparator.newer("1.0-1","1.0-alpha"))
}

class UpdateTest {
    @Test fun preferences() {
        assertFalse(UpdateChecker.available("1","2","2",false,false,false))
        assertFalse(UpdateChecker.available("1","2",null,true,false,false))
        assertFalse(UpdateChecker.available("1","2-beta",null,false,true,false))
        assertTrue(UpdateChecker.available("1","2-beta",null,false,true,true))
        assertTrue(UpdateChecker.available("1","3","2",false,false,false))
    }
}

class SearchTest {
    @Test fun all() = assertEquals("AmizonePlus",Search.query(" AmizonePlus ",false))
    @Test fun androidTopics() {
        val result = Search.query("music",true,Category.Media)
        assertTrue(result.contains("music topic:media-player topic:android"))
        assertTrue(result.contains("topic:android-app"))
    }
    @Test fun direct() {
        val id = "shynxo/AmizonePlus"
        listOf(id,"https://github.com/$id","github.com/$id.git","https://github.com/$id/releases/latest")
            .forEach { assertEquals(id,Search.direct(it)) }
        assertNull(Search.direct("https://example.org/$id"))
        assertNull(Search.direct("owner/.."))
    }
}

class ChecksumTest {
    private val hash = "a".repeat(64)
    @Test fun dedicated() = assertEquals(hash,Verifier.expected(hash,"a.apk",true))
    @Test fun manifest() = assertEquals(hash,Verifier.expected("$hash *a.apk","a.apk",false))
    @Test fun wrongFile() = assertNull(Verifier.expected("$hash  aa.apk","a.apk",false))
    @Test fun missing() = assertNull(Verifier.expected("invalid","a.apk",true))
}

class OwnerSearchTest {
    @Test fun ownerForms() {
        listOf("@shynxo", "github.com/shynxo/", " https://github.com/shynxo ", "user:shynxo")
            .forEach { assertEquals("shynxo", Search.owner(it)) }
        assertEquals("shynxo/AmizonePlus", Search.direct("@shynxo/AmizonePlus"))
    }

    @Test fun separateFromKeywordAndRepoSearch() {
        assertEquals("shynxo", Search.candidate("shynxo"))
        listOf("shynxo", "@", "@../", "@-bad", "https://github.com/shynxo/AmizonePlus",
            "https://example.org/shynxo", "@two words").forEach { assertNull(Search.owner(it)) }
    }
}
