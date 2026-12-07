package com.gimpel.fari.feature.library.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gimpel.fari.core.designsystem.FariDimensions
import com.gimpel.fari.core.designsystem.FariTheme
import com.gimpel.fari.core.domain.model.DeckSummary
import com.gimpel.fari.core.domain.model.CardOrder
import com.gimpel.fari.core.domain.model.SideOrder
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.core.domain.usecase.ObserveTtsModelStatusUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.qualifier.named

@Composable
fun LibraryRoute(
    onImport: () -> Unit,
    onDeckClick: (Long) -> Unit,
    scannerAvailable: Boolean,
    onScan: () -> Unit,
) {
    val context = LocalContext.current
    var notificationPermissionGranted by remember(context) {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationPermissionGranted = granted
    }
    val viewModel: LibraryViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val observeTtsModelStatus: ObserveTtsModelStatusUseCase = koinInject()
    val downloadTtsModel: DownloadTtsModelUseCase = koinInject()
    val applicationScope: CoroutineScope = koinInject(named("applicationScope"))
    val ttsModelStatus = observeTtsModelStatus()
    val modelStatus by ttsModelStatus.collectAsStateWithLifecycle()
    val requestTtsModelDownload: (TtsModelDownloadPolicy) -> Unit = { policy ->
        applicationScope.launch {
            try {
                downloadTtsModel(policy)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Scheduling failures are shown through the model status flow.
            }
        }
    }
    val showNotificationPermissionAction =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermissionGranted
    LibraryScreen(
        state = state,
        ttsModelStatus = modelStatus,
        onImport = onImport,
        onDeckClick = onDeckClick,
        onAction = viewModel::onAction,
        scannerAvailable = scannerAvailable,
        onScan = onScan,
        onDownloadOverMobileData = {
            requestTtsModelDownload(TtsModelDownloadPolicy.AnyConnectedNetwork)
        },
        onRetryTtsModel = {
            requestTtsModelDownload(TtsModelDownloadPolicy.UnmeteredOnly)
        },
        showNotificationPermissionAction = showNotificationPermissionAction,
        onRequestNotificationPermission = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermissionGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        },
    )
}

@Composable
fun LibraryScreen(
    state: LibraryUiState,
    ttsModelStatus: TtsModelStatus = TtsModelStatus.Ready,
    onImport: () -> Unit,
    onDeckClick: (Long) -> Unit,
    onAction: (LibraryAction) -> Unit,
    scannerAvailable: Boolean,
    onScan: () -> Unit,
    onDownloadOverMobileData: () -> Unit = {},
    onRetryTtsModel: () -> Unit = {},
    showNotificationPermissionAction: Boolean = false,
    onRequestNotificationPermission: () -> Unit = {},
) {
    val showScanAction = shouldShowScanAction(state, scannerAvailable)
    when {
        state.isLoading -> LoadingLibrary()
        state.errorMessage != null -> LibraryError(state.errorMessage, onRetry = { onAction(LibraryAction.Retry) })
        state.decks.isEmpty() -> EmptyStateScreen(
            ttsModelStatus = ttsModelStatus,
            onDownloadOverMobileData = onDownloadOverMobileData,
            onRetryTtsModel = onRetryTtsModel,
            showNotificationPermissionAction = showNotificationPermissionAction,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onImportClick = onImport,
            scannerAvailable = showScanAction,
            onScan = onScan,
        )
        else -> ImportedLibraryScreen(
            decks = state.decks,
            ttsModelStatus = ttsModelStatus,
            onImportMore = onImport,
            onDeckClick = onDeckClick,
            onSettingsClick = { deckId -> onAction(LibraryAction.OpenDeckSettings(deckId)) },
            scannerAvailable = showScanAction,
            onScan = onScan,
            onDownloadOverMobileData = onDownloadOverMobileData,
            onRetryTtsModel = onRetryTtsModel,
            showNotificationPermissionAction = showNotificationPermissionAction,
            onRequestNotificationPermission = onRequestNotificationPermission,
        )
    }
    state.editingDeckId?.let { deckId ->
        state.decks.firstOrNull { it.id == deckId }?.let { deck ->
            DeckSettingsSheet(
                deck = deck,
                onSettingsChange = { settings -> onAction(LibraryAction.SaveDeckSettings(deckId, settings)) },
                onDismiss = { onAction(LibraryAction.DismissDeckSettings) },
            )
        }
    }
}

internal fun shouldShowScanAction(state: LibraryUiState, scannerAvailable: Boolean): Boolean =
    scannerAvailable && !state.isLoading && state.errorMessage == null

@Composable
private fun LoadingLibrary() {
    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun LibraryError(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(FariDimensions.space24), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Library problem", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = FariDimensions.space12))
        Button(onClick = onRetry, shape = CircleShape) {
            Text("Try again")
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ImportedLibraryScreen(
    decks: List<DeckSummary>,
    ttsModelStatus: TtsModelStatus,
    onImportMore: () -> Unit,
    onDeckClick: (Long) -> Unit,
    onSettingsClick: (Long) -> Unit,
    scannerAvailable: Boolean,
    onScan: () -> Unit,
    onDownloadOverMobileData: () -> Unit,
    onRetryTtsModel: () -> Unit,
    showNotificationPermissionAction: Boolean,
    onRequestNotificationPermission: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        floatingActionButton = {
            if (scannerAvailable) {
                FloatingActionButton(
                    onClick = onScan,
                    modifier = Modifier.navigationBarsPadding(),
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = "Scan a page")
                }
            }
        },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Fari", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).navigationBarsPadding().padding(FariDimensions.space20),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space12),
        ) {
            TtsModelProgressBanner(
                status = ttsModelStatus,
                onDownloadOverMobileData = onDownloadOverMobileData,
                onRetrySetup = onRetryTtsModel,
                showNotificationPermissionAction = showNotificationPermissionAction,
                onRequestNotificationPermission = onRequestNotificationPermission,
            )
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(FariDimensions.space12),
            ) {
                Text("Your library", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineLarge)
                decks.forEach { deck ->
                    Card(
                        onClick = { onDeckClick(deck.id) },
                        modifier = Modifier.fillMaxWidth().border(FariDimensions.borderWidth, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        elevation = CardDefaults.cardElevation(defaultElevation = FariDimensions.cardElevation),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(FariDimensions.space16), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(deck.name, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                                Text("${deck.cardCount} cards", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                                Text(
                                    deckPlaybackBadges(deck),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                }
                Button(
                    onClick = onImportMore,
                    modifier = Modifier.fillMaxWidth().padding(top = FariDimensions.space6),
                    shape = CircleShape,
                ) { Text("Import another file") }
                Spacer(Modifier.padding(bottom = FariDimensions.space12))
            }
        }
    }
}

private fun deckPlaybackBadges(deck: DeckSummary): String {
    val front = SupportedSpeechLanguages.nameOf(deck.frontLanguageCode) ?: "Front"
    val back = SupportedSpeechLanguages.nameOf(deck.backLanguageCode) ?: "Back"
    return buildList {
        add(if (deck.settings.sideOrder == SideOrder.FRONT_THEN_BACK) "$front → $back" else "$back → $front")
        if (deck.settings.autoPlay) add("Auto")
        add(if (deck.settings.cardOrder == CardOrder.SHUFFLED) "Shuffle" else "Sorted")
    }.joinToString(" · ")
}

@Preview(showBackground = true, name = "Imported library")
@Composable
private fun LibraryScreenPreview() {
    LibraryPreviewContent(darkTheme = false)
}

@Preview(showBackground = true, name = "Imported library · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LibraryScreenDarkPreview() {
    LibraryPreviewContent(darkTheme = true)
}

@Preview(showBackground = true, name = "Library loading")
@Composable
private fun LibraryLoadingPreview() {
    FariTheme {
        LibraryScreen(
            state = LibraryUiState(),
            onImport = {},
            onDeckClick = {},
            onAction = {},
            scannerAvailable = false,
            onScan = {},
        )
    }
}

@Preview(showBackground = true, name = "Library error · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LibraryErrorPreview() {
    FariTheme(darkTheme = true) {
        LibraryScreen(
            state = LibraryUiState(isLoading = false, errorMessage = "The library could not be loaded."),
            onImport = {},
            onDeckClick = {},
            onAction = {},
            scannerAvailable = false,
            onScan = {},
        )
    }
}

@Composable
private fun LibraryPreviewContent(darkTheme: Boolean) {
    FariTheme(darkTheme = darkTheme) {
        LibraryScreen(
            state = LibraryUiState(
                isLoading = false,
                decks = listOf(
                    DeckSummary("English — Everyday phrases", cardCount = 128, id = 1),
                    DeckSummary("English — Food & cafés", cardCount = 76, id = 2),
                    DeckSummary("Polish — First conversations", cardCount = 214, id = 3),
                ),
            ),
            onImport = {},
            onDeckClick = {},
            onAction = {},
            scannerAvailable = false,
            onScan = {},
        )
    }
}
