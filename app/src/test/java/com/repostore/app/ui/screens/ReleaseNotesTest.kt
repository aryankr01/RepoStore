package com.repostore.app.ui.screens

import org.junit.Assert.*
import org.junit.Test

class ReleaseNotesTest {
    @Test fun formatsHeadingsAndLists() {
        val result = releaseNotes("## Changes\n- **Fix** [issue](https://example.org)\n- `v2`")
        assertEquals("Changes\n• Fix issue\n• v2", result.text)
        assertTrue(result.spanStyles.any { it.start == 0 && it.end == 7 })
        assertEquals(1, result.getLinkAnnotations(0, result.length).size)
    }

    @Test fun preservesCodeAndIssueNumbers() {
        assertEquals("#42\n## sample", releaseNotes("#42\n```\n## sample\n```").text)
    }
}
