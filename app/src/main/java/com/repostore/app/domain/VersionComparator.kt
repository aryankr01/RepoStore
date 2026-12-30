package com.repostore.app.domain

object VersionComparator {
    private val format = Regex("""[vV]?(\d+(?:\.\d+)*)(?:-?([A-Za-z][\w.-]*|\d[\w.-]*))?""")
    private fun parse(value: String) = format.matchEntire(value.trim().substringBefore('+'))?.groupValues

    fun newer(tag: String, installed: String): Boolean {
        val a = parse(tag) ?: return false
        val b = parse(installed) ?: return false
        val left = a[1].split('.')
        val right = b[1].split('.')
        for (i in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrElse(i) { "0" }.toBigInteger()
            val y = right.getOrElse(i) { "0" }.toBigInteger()
            if (x != y) return x > y
        }
        if (a[2].isEmpty() || b[2].isEmpty()) return a[2].isEmpty() && b[2].isNotEmpty()
        val parts = Regex("""\d+|[^\d.]+""")
        fun split(s: String) = parts.findAll(s.lowercase()).map { it.value }.toList()
        val x = split(a[2])
        val y = split(b[2])
        for (i in 0 until minOf(x.size, y.size)) {
            val n = x[i].toBigIntegerOrNull()
            val m = y[i].toBigIntegerOrNull()
            val result = when {
                n != null && m != null -> n.compareTo(m)
                n != null -> -1
                m != null -> 1
                else -> x[i].compareTo(y[i])
            }
            if (result != 0) return result > 0
        }
        return x.size > y.size
    }
}

object UpdateChecker {
    fun available(installed: String, tag: String, skipped: String?, ignored: Boolean,
                  prerelease: Boolean, includePre: Boolean) =
        !ignored && skipped != tag && (!prerelease || includePre) && VersionComparator.newer(tag, installed)
}
