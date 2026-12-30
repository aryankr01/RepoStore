package com.repostore.app.domain

data class Pick(val best: Asset?, val candidates: List<Asset>, val abi: String?)

object ApkPicker {
    private val patterns = mapOf(
        "arm64-v8a" to "arm64(?:[-_]v8a)?|aarch64",
        "armeabi-v7a" to "armeabi[-_]v7a|armv7a?|arm32",
        "x86_64" to "x86[-_]64|amd64|x64",
        "x86" to "x86(?![-_]64)|i686",
        "unsupported" to "mips64?|riscv64|armeabi(?![-_]v7a)"
    ).mapValues { Regex("(?<![a-z0-9])(?:${it.value})(?![a-z0-9])", RegexOption.IGNORE_CASE) }

    fun pick(assets: List<Asset>, abis: List<String>): Pick {
        val all = assets.filter { it.name.endsWith(".apk", true) }
        fun index(a: Asset): Int {
            val matches = patterns.filterValues { it.containsMatchIn(a.name) }.keys
            if (matches.isEmpty()) return abis.size
            return abis.indexOfFirst { it in matches }
        }
        val best = all.filter { index(it) >= 0 }.minWithOrNull(
            compareBy<Asset> { it.name.contains("debug", true) || it.name.contains("unsigned", true) }
                .thenBy { index(it) }.thenByDescending { it.name.contains("universal", true) }
        )
        return Pick(best, all, best?.let { abis.getOrNull(index(it)) ?: "universal" })
    }
}
