package com.gimpel.fari.core.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.gimpel.fari.feature.deckimport.presentation.DeckImportRoute
import com.gimpel.fari.feature.library.presentation.LibraryRoute
import com.gimpel.fari.feature.library.presentation.SetupRoute
import com.gimpel.fari.feature.ocr.isOcrScannerAvailable
import com.gimpel.fari.feature.ocr.presentation.OcrRoute
import com.gimpel.fari.feature.study.presentation.StudyRoute
import kotlinx.serialization.Serializable

@Serializable
internal data object SessionsKey : NavKey

@Serializable
internal data object LibraryKey : NavKey

@Serializable
internal data object SetupKey : NavKey

@Serializable
internal data object SettingsKey : NavKey

@Serializable
internal data object ImportKey : NavKey

@Serializable
private data class StudyKey(val deckId: Long) : NavKey

@Serializable
internal data object OcrKey : NavKey

internal fun shouldPushOcrRoute(backStack: List<NavKey>): Boolean =
    backStack.lastOrNull() == LibraryKey || backStack.lastOrNull() == SetupKey

internal fun shouldPopOcrRoute(backStack: List<NavKey>): Boolean =
    backStack.size > 1 && backStack.lastOrNull() == OcrKey

private enum class AppTab(
    val label: String,
    val icon: ImageVector,
) {
    SESSIONS("sessions", Icons.Outlined.History),
    LIBRARY("library", Icons.AutoMirrored.Outlined.LibraryBooks),
    SETTINGS("Settings", Icons.Outlined.Settings),
}

@Composable
fun AppNavigation() {
    val sessionsBackStack = rememberNavBackStack(SessionsKey)
    val libraryBackStack = rememberNavBackStack(SetupKey)
    val settingsBackStack = rememberNavBackStack(SettingsKey)
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.LIBRARY) }

    val appEntryProvider = entryProvider<NavKey> {
        entry<SessionsKey> {
            TabPlaceholderScreen(
                title = "Sessions",
                message = "Your study sessions will appear here.",
            )
        }
        entry<LibraryKey> {
            val context = LocalContext.current
            val scannerAvailable = remember(context) { isOcrScannerAvailable(context) }
            LibraryRoute(
                onImport = { libraryBackStack.add(ImportKey) },
                onDeckClick = { deckId -> libraryBackStack.add(StudyKey(deckId)) },
                onOpenSetup = {
                    if (libraryBackStack.lastOrNull() == LibraryKey) {
                        libraryBackStack[libraryBackStack.lastIndex] = SetupKey
                    }
                },
                scannerAvailable = scannerAvailable,
                onScan = {
                    if (shouldPushOcrRoute(libraryBackStack)) libraryBackStack.add(OcrKey)
                },
            )
        }
        entry<SetupKey> {
            val context = LocalContext.current
            val scannerAvailable = remember(context) { isOcrScannerAvailable(context) }
            SetupRoute(
                onImport = { libraryBackStack.add(ImportKey) },
                scannerAvailable = scannerAvailable,
                onScan = {
                    if (shouldPushOcrRoute(libraryBackStack)) libraryBackStack.add(OcrKey)
                },
                onNavigateToLibrary = {
                    if (libraryBackStack.lastOrNull() == SetupKey) {
                        libraryBackStack[libraryBackStack.lastIndex] = LibraryKey
                    }
                },
            )
        }
        entry<SettingsKey> {
            TabPlaceholderScreen(
                title = "Settings",
                message = "App settings will appear here.",
            )
        }
        entry<ImportKey> {
            DeckImportRoute(
                onNavigateBack = { if (libraryBackStack.size > 1) libraryBackStack.removeLastOrNull() },
                onImportCompleted = {
                    val setupBelowImport = libraryBackStack.size > 1 &&
                        libraryBackStack[libraryBackStack.lastIndex - 1] == SetupKey
                    if (setupBelowImport) {
                        libraryBackStack[libraryBackStack.lastIndex - 1] = LibraryKey
                        libraryBackStack.removeLastOrNull()
                    } else if (libraryBackStack.size > 1) {
                        libraryBackStack.removeLastOrNull()
                    }
                },
            )
        }
        entry<StudyKey> { key ->
            StudyRoute(
                deckId = key.deckId,
                onNavigateBack = { if (libraryBackStack.size > 1) libraryBackStack.removeLastOrNull() },
            )
        }
        entry<OcrKey> {
            OcrRoute(
                onNavigateBack = {
                    if (shouldPopOcrRoute(libraryBackStack)) libraryBackStack.removeLastOrNull()
                },
            )
        }
    }
    val sessionsEntries = rememberDecoratedNavEntries(
        sessionsBackStack,
        listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        appEntryProvider,
    )
    val libraryEntries = rememberDecoratedNavEntries(
        libraryBackStack,
        listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        appEntryProvider,
    )
    val settingsEntries = rememberDecoratedNavEntries(
        settingsBackStack,
        listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        appEntryProvider,
    )
    val (activeBackStack, activeEntries) = when (selectedTab) {
        AppTab.SESSIONS -> sessionsBackStack to sessionsEntries
        AppTab.LIBRARY -> libraryBackStack to libraryEntries
        AppTab.SETTINGS -> settingsBackStack to settingsEntries
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (activeBackStack.size == 1) {
                AppBottomNavigationBar(
                    selectedTab = selectedTab,
                    onTabSelected = { selectedTab = it },
                )
            }
        },
    ) { contentPadding ->
        NavDisplay(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .consumeWindowInsets(contentPadding),
            entries = activeEntries,
            onBack = { if (activeBackStack.size > 1) activeBackStack.removeLastOrNull() },
        )
    }
}

@Composable
private fun AppBottomNavigationBar(
    selectedTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
) {
    NavigationBar {
        AppTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = selectedTab == tab,
                onClick = { onTabSelected(tab) },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label) },
            )
        }
    }
}
