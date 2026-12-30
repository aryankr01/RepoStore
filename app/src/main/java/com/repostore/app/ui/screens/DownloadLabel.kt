package com.repostore.app.ui.screens

import java.util.Locale

fun downloadPercent(bytes: Long, total: Long): Int? = when {
    total <= 0 -> null
    bytes <= 0 -> 0
    bytes >= total -> 100
    bytes <= Long.MAX_VALUE / 100 -> (bytes * 100 / total).toInt()
    else -> (bytes.toDouble() * 100 / total).toInt().coerceAtMost(99)
}

fun downloadLabel(bytes: Long, total: Long): String {
    fun mb(value: Long) = "%.1f".format(Locale.ROOT, value / 1e6)
    val percent = downloadPercent(bytes, total)
        ?: return "Downloading · ${mb(bytes.coerceAtLeast(0))} MB"
    return "Downloading $percent% · ${mb(bytes.coerceIn(0, total))} of ${mb(total)} MB"
}
