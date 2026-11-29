package com.gimpel.fari.feature.library.presentation

import org.junit.Assert.assertEquals
import org.junit.Test

class DeckSettingsSheetTest {
    @Test
    fun `selected tags missing from imported deck remain available to remove`() {
        assertEquals(false, shouldShowNoTagFilters(emptyMap(), setOf("old-tag")))
        assertEquals(
            mapOf("old-tag" to 0, "current-tag" to 2),
            visibleTagFilters(mapOf("current-tag" to 2), setOf("old-tag")),
        )
    }
}
