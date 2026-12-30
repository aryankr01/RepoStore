package com.repostore.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadLabelTest {
    @Test fun knownSize() {
        for (p in listOf(0, 1, 50, 100)) {
            assertEquals("Downloading $p% · $p.0 of 100.0 MB", downloadLabel(p * 1_000_000L, 100_000_000))
        }
        assertEquals(downloadLabel(0, 100), downloadLabel(-1, 100))
        assertEquals(downloadLabel(100, 100), downloadLabel(101, 100))
    }

    @Test fun unknownSize() {
        for (total in listOf(0L, -1L)) {
            assertEquals("Downloading · 1.5 MB", downloadLabel(1_500_000, total))
        }
    }
}
