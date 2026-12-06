package com.gimpel.fari.core.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.gimpel.fari.feature.deckimport.presentation.DeckImportRoute
import com.gimpel.fari.feature.library.presentation.LibraryRoute
import com.gimpel.fari.feature.ocr.isOcrScannerAvailable
import com.gimpel.fari.feature.ocr.presentation.OcrRoute
import com.gimpel.fari.feature.study.domain.DownloadTtsModelUseCase
import com.gimpel.fari.feature.study.domain.ObserveTtsModelStatusUseCase
import com.gimpel.fari.feature.study.presentation.StudyRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import kotlinx.serialization.Serializable

@Serializable
internal data object LibraryKey : NavKey

@Serializable
internal data object ImportKey : NavKey

@Serializable
private data class StudyKey(val deckId: Long) : NavKey

@Serializable
internal data object OcrKey : NavKey

internal fun shouldPushOcrRoute(backStack: List<NavKey>): Boolean = backStack.lastOrNull() == LibraryKey

internal fun shouldPopOcrRoute(backStack: List<NavKey>): Boolean =
    backStack.size > 1 && backStack.lastOrNull() == OcrKey

@Composable
fun AppNavigation() {
    val observeTtsModelStatus: ObserveTtsModelStatusUseCase = koinInject()
    val downloadTtsModel: DownloadTtsModelUseCase = koinInject()
    val ttsModelStatus = observeTtsModelStatus()
    val downloadScope = rememberCoroutineScope()
    val startTtsModelDownload: () -> Unit = {
        downloadScope.launch {
            try {
                downloadTtsModel()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Scheduling failures should not block the library.
            }
        }
    }
    val backStack = rememberNavBackStack(LibraryKey)
    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = { key ->
            when (key) {
                LibraryKey -> NavEntry(key) {
                    val context = LocalContext.current
                    val scannerAvailable = remember(context) { isOcrScannerAvailable(context) }
                    LibraryRoute(
                        onImport = { backStack.add(ImportKey) },
                        onDeckClick = { deckId -> backStack.add(StudyKey(deckId)) },
                        scannerAvailable = scannerAvailable,
                        ttsModelStatus = ttsModelStatus,
                        onDownloadTtsModel = startTtsModelDownload,
                        onScan = {
                            if (shouldPushOcrRoute(backStack)) backStack.add(OcrKey)
                        },
                    )
                }
                ImportKey -> NavEntry(key) {
                    DeckImportRoute(onNavigateBack = { if (backStack.size > 1) backStack.removeLastOrNull() })
                }
                is StudyKey -> NavEntry(key) {
                    StudyRoute(
                        deckId = key.deckId,
                        onNavigateBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                    )
                }
                OcrKey -> NavEntry(key) {
                    OcrRoute(
                        onNavigateBack = {
                            if (shouldPopOcrRoute(backStack)) backStack.removeLastOrNull()
                        },
                    )
                }
                else -> error("Unknown navigation key: $key")
            }
        },
    )
}
