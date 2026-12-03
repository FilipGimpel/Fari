package com.gimpel.fari.feature.ocr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrScannerAvailabilityTest {
    @Test
    fun `scanner is unavailable immediately below the minimum total RAM`() {
        assertFalse(isScannerSupportedByRam(1_699_999_999L))
    }

    @Test
    fun `scanner is available at the minimum total RAM`() {
        assertTrue(isScannerSupportedByRam(1_700_000_000L))
    }
}
