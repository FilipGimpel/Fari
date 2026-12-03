package com.gimpel.fari.feature.ocr

import android.app.ActivityManager
import android.content.Context

const val MINIMUM_SCANNER_RAM_BYTES = 1_700_000_000L

fun isScannerSupportedByRam(totalRamBytes: Long): Boolean =
    totalRamBytes >= MINIMUM_SCANNER_RAM_BYTES

fun isOcrScannerAvailable(context: Context): Boolean {
    val activityManager = context.getSystemService(ActivityManager::class.java) ?: return false
    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memoryInfo)
    return isScannerSupportedByRam(memoryInfo.totalMem)
}
