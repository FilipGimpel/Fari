package com.gimpel.fari.core.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.gimpel.fari.feature.deckimport.presentation.ImportAction
import com.gimpel.fari.feature.deckimport.presentation.ImportEffect
import com.gimpel.fari.feature.deckimport.presentation.ImportViewModel
import com.gimpel.fari.feature.library.presentation.LibraryScreen
import com.gimpel.fari.feature.library.presentation.LibraryViewModel
import com.gimpel.fari.feature.deckimport.presentation.DeckImportScreen
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel

@Serializable
private data object LibraryKey : NavKey

@Serializable
private data object ImportKey : NavKey

@Composable
fun AppNavigation() {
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
                    val viewModel: LibraryViewModel = koinViewModel()
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    LibraryScreen(
                        state = state,
                        onImport = { backStack.add(ImportKey) },
                        onAction = viewModel::onAction,
                    )
                }
                ImportKey -> NavEntry(key) {
                    val viewModel: ImportViewModel = koinViewModel()
                    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri == null) {
                            viewModel.onAction(ImportAction.PickerCancelled)
                        } else {
                            viewModel.onAction(ImportAction.FileSelected(uri.toString()))
                        }
                    }
                    LaunchedEffect(viewModel) {
                        viewModel.effects.collect { effect ->
                            when (effect) {
                                ImportEffect.OpenFilePicker -> documentPicker.launch(
                                    arrayOf("text/plain", "application/octet-stream"),
                                )
                                ImportEffect.NavigateBack -> if (backStack.size > 1) backStack.removeLastOrNull()
                            }
                        }
                    }
                    LaunchedEffect(viewModel) { viewModel.onScreenStarted() }
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    DeckImportScreen(state = state, onAction = viewModel::onAction)
                }
                else -> error("Unknown navigation key: $key")
            }
        },
    )
}
