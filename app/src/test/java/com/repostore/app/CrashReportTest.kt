package com.repostore.app

import org.junit.Assert.*
import org.junit.Test

class CrashReportTest {
    @Test fun keepsCausesAndLocationsWithoutExceptionMessages() {
        val cause = IllegalStateException("private code")
        cause.stackTrace = arrayOf(StackTraceElement("com.repostore.app.MainActivity", "startStore", "MainActivity.kt", 42))
        val result = CrashReport.describe(RuntimeException("private token", cause))
        assertTrue(result.contains("Caused by java.lang.IllegalStateException"))
        assertTrue(result.contains("MainActivity.startStore:42"))
        assertFalse(result.contains("private"))
    }

    @Test fun stopsAtBoundedDepthForCyclicCauses() {
        val first = Exception()
        val second = Exception(first)
        first.initCause(second)
        assertEquals(5, Regex("Caused by").findAll(CrashReport.describe(first)).count())
    }
}
