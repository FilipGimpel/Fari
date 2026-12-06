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
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.gimpel.fari.feature.deckimport.presentation.DeckImportRoute
import com.gimpel.fari.feature.library.presentation.LibraryRoute
import com.gimpel.fari.feature.ocr.isOcrScannerAvailable
import com.gimpel.fari.feature.ocr.presentation.OcrRoute
import com.gimpel.fari.feature.study.presentation.StudyRoute
import kotlinx.serialization.Serializable

@Serializable
internal data object SessionsKey : NavKey

@Serializable
internal data object LibraryKey : NavKey

@Serializable
internal data object SettingsKey : NavKey

@Serializable
internal data object ImportKey : NavKey

@Serializable
private data class StudyKey(val deckId: Long) : NavKey

@Serializable
internal data object OcrKey : NavKey

internal fun shouldPushOcrRoute(backStack: List<NavKey>): Boolean = backStack.lastOrNull() == LibraryKey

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
    val libraryBackStack = rememberNavBackStack(LibraryKey)
    val settingsBackStack = rememberNavBackStack(SettingsKey)
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.LIBRARY) }
    val activeBackStack = when (selectedTab) {
        AppTab.SESSIONS -> sessionsBackStack
        AppTab.LIBRARY -> libraryBackStack
        AppTab.SETTINGS -> settingsBackStack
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
            backStack = activeBackStack,
            onBack = { if (activeBackStack.size > 1) activeBackStack.removeLastOrNull() },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = { key ->
                when (key) {
                    SessionsKey -> NavEntry(key) {
                        TabPlaceholderScreen(
                            title = "Sessions",
                            message = "Your study sessions will appear here.",
                        )
                    }
                    LibraryKey -> NavEntry(key) {
                        val context = LocalContext.current
                        val scannerAvailable = remember(context) { isOcrScannerAvailable(context) }
                        LibraryRoute(
                            onImport = { libraryBackStack.add(ImportKey) },
                            onDeckClick = { deckId -> libraryBackStack.add(StudyKey(deckId)) },
                            scannerAvailable = scannerAvailable,
                            onScan = {
                                if (shouldPushOcrRoute(libraryBackStack)) libraryBackStack.add(OcrKey)
                            },
                        )
                    }
                    SettingsKey -> NavEntry(key) {
                        TabPlaceholderScreen(
                            title = "Settings",
                            message = "App settings will appear here.",
                        )
                    }
                    ImportKey -> NavEntry(key) {
                        DeckImportRoute(
                            onNavigateBack = { if (libraryBackStack.size > 1) libraryBackStack.removeLastOrNull() },
                        )
                    }
                    is StudyKey -> NavEntry(key) {
                        StudyRoute(
                            deckId = key.deckId,
                            onNavigateBack = { if (libraryBackStack.size > 1) libraryBackStack.removeLastOrNull() },
                        )
                    }
                    OcrKey -> NavEntry(key) {
                        OcrRoute(
                            onNavigateBack = {
                                if (shouldPopOcrRoute(libraryBackStack)) libraryBackStack.removeLastOrNull()
                            },
                        )
                    }
                    else -> error("Unknown navigation key: $key")
                }
            },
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
