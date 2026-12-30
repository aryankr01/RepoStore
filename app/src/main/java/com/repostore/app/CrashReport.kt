package com.repostore.app

import android.content.Context
import android.os.Build
import java.io.File

/** Debug builds only. No exception messages, request data, or credentials. */
internal object CrashReport {
    private fun file(context: Context) = File(context.noBackupFilesDir, "last-failure.txt")

    fun install(context: Context) {
        if (!BuildConfig.DEBUG) return
        val previous = Thread.getDefaultUncaughtExceptionHandler() ?: return
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                runCatching {
                    file(context).writeText("RepoStore · Android API ${Build.VERSION.SDK_INT}\n" + describe(error))
                }
            } finally {
                previous.uncaughtException(thread, error)
            }
        }
    }

    fun read(context: Context): String? {
        if (!BuildConfig.DEBUG) return null
        return runCatching { file(context).takeIf { it.isFile }?.readText() }.getOrNull()
    }

    fun dismiss(context: Context) {
        file(context).delete()
    }

    fun describe(error: Throwable): String = buildString {
        generateSequence(error) { it.cause }.take(6).forEachIndexed { index, cause ->
            if (index > 0) append("\nCaused by ")
            appendLine(cause.javaClass.name)
            val frames = cause.stackTrace
            (frames.take(6) + frames.filter { it.className.startsWith("com.repostore.app.") }.take(5))
                .distinct().forEach { appendLine("  ${it.className}.${it.methodName}:${it.lineNumber}") }
        }
    }
}
