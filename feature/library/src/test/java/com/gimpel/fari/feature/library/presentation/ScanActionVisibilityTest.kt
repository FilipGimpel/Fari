package com.gimpel.fari.feature.library.presentation

import com.gimpel.fari.core.domain.model.DeckSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanActionVisibilityTest {
    @Test
    fun `scan action is available on empty and populated library states when scanner is available`() {
        val emptyLibrary = LibraryUiState(isLoading = false)
        val populatedLibrary = LibraryUiState(
            isLoading = false,
            decks = listOf(DeckSummary("Italian", 12, id = 1L)),
        )

        assertTrue(shouldShowScanAction(emptyLibrary, scannerAvailable = true))
        assertTrue(shouldShowScanAction(populatedLibrary, scannerAvailable = true))
    }

    @Test
    fun `scan action is hidden when scanner is unavailable or library is not ready`() {
        val emptyLibrary = LibraryUiState(isLoading = false)
        val loadingLibrary = LibraryUiState(isLoading = true)
        val failedLibrary = LibraryUiState(isLoading = false, errorMessage = "Could not load library")

        assertFalse(shouldShowScanAction(emptyLibrary, scannerAvailable = false))
        assertFalse(shouldShowScanAction(loadingLibrary, scannerAvailable = true))
        assertFalse(shouldShowScanAction(failedLibrary, scannerAvailable = true))
    }
}
