package com.repostore.app.install

import com.repostore.app.domain.Asset

object Verifier {
    private val hash = Regex("[a-fA-F0-9]{64}")
    fun checksum(assets: List<Asset>, apk: String): Asset? =
        assets.firstOrNull { it.name.lowercase() in listOf("$apk.sha256","$apk.sha256.txt","$apk.sha256sum").map(String::lowercase) }
            ?: assets.firstOrNull { it.name.lowercase().removeSuffix(".txt") in
                setOf("sha256sums","sha256sum","checksums","sha256","checksums.sha256","sha256sum.txt","sha256checksums") }

    fun expected(text: String, apk: String, dedicated: Boolean): String? {
        for (line in text.lineSequence().map { it.trim() }) {
            val digest = hash.find(line)?.value ?: continue
            if (dedicated && line == digest) return digest
            if (line.startsWith(digest) && line.drop(64).trim().removePrefix("*").removePrefix("./") == apk) return digest
            if (line == "SHA256 ($apk) = $digest") return digest
        }
        return null
    }
}
