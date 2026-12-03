package com.gimpel.fari.core.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppNavigationGuardTest {
    @Test
    fun `scan can be opened only while the library is the top destination`() {
        assertTrue(shouldPushOcrRoute(listOf(LibraryKey)))
        assertFalse(shouldPushOcrRoute(listOf(LibraryKey, OcrKey)))
    }

    @Test
    fun `OCR completion can pop only when OCR is the top destination`() {
        assertTrue(shouldPopOcrRoute(listOf(LibraryKey, OcrKey)))
        assertFalse(shouldPopOcrRoute(listOf(LibraryKey)))
        assertFalse(shouldPopOcrRoute(listOf(LibraryKey, ImportKey)))
        assertFalse(shouldPopOcrRoute(listOf(OcrKey)))
    }
}
