package com.gimpel.fari.feature.study.presentation

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gimpel.fari.core.designsystem.FariDimensions
import com.gimpel.fari.core.designsystem.FariTheme
import com.gimpel.fari.core.domain.model.StudyCard
import com.gimpel.fari.core.domain.model.StudyDeck
import com.gimpel.fari.core.domain.model.SupportedSpeechLanguages
import com.gimpel.fari.core.domain.model.TtsModelStatus
import com.gimpel.fari.feature.study.domain.StudySession
import com.gimpel.fari.feature.study.domain.StudySide
import com.gimpel.fari.feature.study.domain.StudyStep
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun StudyRoute(deckId: Long, onNavigateBack: () -> Unit) {
    val viewModel: StudyViewModel = koinViewModel(parameters = { org.koin.core.parameter.parametersOf(deckId) })
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.onAction(StudyAction.DownloadModel)
    }
    val onAction: (StudyAction) -> Unit = { action ->
        if (action == StudyAction.DownloadModel && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.onAction(action)
        }
    }
    StudyScreen(state = state, onAction = onAction, onNavigateBack = onNavigateBack)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun StudyScreen(
    state: StudyUiState,
    onAction: (StudyAction) -> Unit,
    onNavigateBack: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        state.deck?.name ?: "Study",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                actions = {
                    IconButton(onClick = { onAction(StudyAction.StopSpeech) }, enabled = state.isSpeaking || state.isAutoPlaying) {
                        Icon(Icons.Outlined.Close, contentDescription = "Stop playback", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        when {
            state.isLoading -> Column(
                Modifier.fillMaxSize().padding(padding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator() }
            state.deck == null -> MessageContent(
                modifier = Modifier.fillMaxSize().padding(padding).padding(FariDimensions.space24),
                text = state.errorMessage ?: "This deck could not be found.",
                onBack = onNavigateBack,
            )
            state.session?.steps.isNullOrEmpty() -> MessageContent(
                modifier = Modifier.fillMaxSize().padding(padding).padding(FariDimensions.space24),
                text = state.errorMessage ?: "This deck has no cards to study.",
                onBack = onNavigateBack,
            )
            state.modelStatus !is TtsModelStatus.Ready -> ModelSetupContent(
                modifier = Modifier.fillMaxSize().padding(padding).padding(FariDimensions.space24),
                status = state.modelStatus,
                onDownload = { onAction(StudyAction.DownloadModel) },
                onDownloadOverMobileData = { onAction(StudyAction.DownloadModelOverMobileData) },
            )
            else -> StudyCardContent(
                modifier = Modifier.fillMaxSize().padding(padding).padding(FariDimensions.space20),
                deck = state.deck,
                state = state,
                onAction = onAction,
            )
        }
    }
}

@Composable
private fun ModelSetupContent(
    modifier: Modifier,
    status: TtsModelStatus,
    onDownload: () -> Unit,
    onDownloadOverMobileData: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FariDimensions.space12, Alignment.CenterVertically),
    ) {
        Text("Setting up voice model", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            "The multilingual voice model is downloaded separately from the app and kept on this device. After setup, card speech works offline.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Text("Model weights are licensed under Apache 2.0.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { uriHandler.openUri(MODEL_LICENSE_URL) }) { Text("Read model license") }
        when (status) {
            TtsModelStatus.NoInternetConnection -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WifiOff, contentDescription = null)
                    Text(
                        "Connect to Wi-Fi or mobile data to download the voice",
                        modifier = Modifier.padding(start = FariDimensions.space8),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                Button(
                    onClick = { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) },
                    shape = CircleShape,
                ) {
                    Text("Open network settings")
                    Icon(Icons.Outlined.Settings, contentDescription = null)
                }
            }
            TtsModelStatus.WaitingForMobileData -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.WifiOff, contentDescription = null)
                    Text(
                        "Download paused because you're connected to mobile data.",
                        modifier = Modifier.padding(start = FariDimensions.space8),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                FilledTonalButton(
                    onClick = onDownloadOverMobileData,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = FariDimensions.space20),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.tertiary,
                    ),
                ) {
                    Text("Download over cellular data anyway", modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.FileDownload, contentDescription = null)
                }
            }
            is TtsModelStatus.Downloading -> {
                val progress = status.progress
                if (progress == null) CircularProgressIndicator()
                else CircularProgressIndicator(progress = { progress })
                Text(
                    progress?.let { "Downloading " + (it * 100).toInt() + "%" } ?: "Downloading voice model…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is TtsModelStatus.Preparing -> {
                val progress = status.progress
                if (progress == null) CircularProgressIndicator()
                else CircularProgressIndicator(progress = { progress })
                Text(
                    progress?.let { "Preparing " + (it * 100).toInt() + "%" } ?: "Preparing voice model…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            is TtsModelStatus.Failed -> {
                Text(status.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                Button(onClick = onDownload, shape = CircleShape) { Text("Retry setup") }
            }
            else -> Button(onClick = onDownload, shape = CircleShape) { Text("Download voice model") }
        }
    }
}

private const val MODEL_LICENSE_URL = "https://huggingface.co/csukuangfj/kokoro-multi-lang-v1_0/blob/main/LICENSE"

@Composable
private fun StudyCardContent(
    modifier: Modifier,
    deck: StudyDeck,
    state: StudyUiState,
    onAction: (StudyAction) -> Unit,
) {
    val card = state.currentCard ?: return
    val currentLanguage = if (state.isBackVisible) deck.backLanguageCode else deck.frontLanguageCode
    val displayText = if (state.isBackVisible) card.backText else card.frontText
    Column(modifier, verticalArrangement = Arrangement.spacedBy(FariDimensions.space16)) {
        Text(
            "Card ${state.cardIndex + 1} of ${deck.cards.size} · Step ${state.currentStepIndex + 1} of ${state.session?.steps?.size ?: 0}",
            modifier = Modifier.align(Alignment.CenterHorizontally),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
        Card(
            modifier = Modifier.fillMaxWidth().weight(1f),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Column(
                Modifier.fillMaxSize().padding(FariDimensions.space24),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    if (state.isBackVisible) "BACK · ${languageLabel(currentLanguage)}" else "FRONT · ${languageLabel(currentLanguage)}",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    displayText,
                    modifier = Modifier.fillMaxWidth().padding(vertical = FariDimensions.space24),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(FariDimensions.space8), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { onAction(StudyAction.Replay) }, enabled = displayText.isNotBlank()) {
                        Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(" Replay")
                    }
                    if (state.isAutoPlaying) {
                        Text("Playing deck…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    } else if (state.isSpeaking) {
                        Text("Speaking…", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        state.errorMessage?.let { message ->
            Text(message, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(FariDimensions.space12)) {
            OutlinedButton(
                onClick = { onAction(StudyAction.PreviousStep) },
                enabled = state.currentStepIndex > 0,
                modifier = Modifier.weight(1f),
                shape = CircleShape,
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                Text(" Previous")
            }
            Button(
                onClick = { onAction(StudyAction.NextStep) },
                enabled = state.currentStepIndex < (state.session?.steps?.lastIndex ?: 0),
                modifier = Modifier.weight(1f),
                shape = CircleShape,
            ) {
                Text("Next ")
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null)
            }
        }
    }
}

@Composable
private fun MessageContent(modifier: Modifier, text: String, onBack: () -> Unit) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(FariDimensions.space12, Alignment.CenterVertically),
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        TextButton(onClick = onBack) { Text("Back to library") }
    }
}

private fun languageLabel(languageCode: String?): String =
    SupportedSpeechLanguages.nameOf(languageCode) ?: "Language not set"

private val previewStudyDeck = StudyDeck(
    id = 1,
    name = "Everyday English",
    frontLanguageCode = "en",
    backLanguageCode = "ja",
    cards = listOf(
        StudyCard(id = 1, frontText = "Good morning.", backText = "おはようございます。"),
        StudyCard(id = 2, frontText = "Where is the station?", backText = "駅はどこですか？"),
    ),
)

private val previewStudySession = StudySession(
    cards = previewStudyDeck.cards,
    steps = listOf(
        StudyStep(cardIndex = 0, side = StudySide.FRONT),
        StudyStep(cardIndex = 0, side = StudySide.BACK),
        StudyStep(cardIndex = 1, side = StudySide.FRONT),
        StudyStep(cardIndex = 1, side = StudySide.BACK),
    ),
)

private fun previewStudyState(
    currentStepIndex: Int = 0,
    modelStatus: TtsModelStatus = TtsModelStatus.Ready,
) = StudyUiState(
    isLoading = false,
    deck = previewStudyDeck,
    session = previewStudySession,
    currentStepIndex = currentStepIndex,
    modelStatus = modelStatus,
)

@Composable
private fun StudyPreviewContent(state: StudyUiState, darkTheme: Boolean = false) {
    FariTheme(darkTheme = darkTheme) {
        StudyScreen(state = state, onAction = {}, onNavigateBack = {})
    }
}

@Preview(showBackground = true, name = "Study · Loading")
@Composable
private fun StudyLoadingPreview() {
    StudyPreviewContent(StudyUiState())
}

@Preview(showBackground = true, name = "Study · Deck not found")
@Composable
private fun StudyDeckNotFoundPreview() {
    StudyPreviewContent(
        StudyUiState(isLoading = false, errorMessage = "This deck could not be found."),
    )
}

@Preview(showBackground = true, name = "Study · Empty deck")
@Composable
private fun StudyEmptyDeckPreview() {
    StudyPreviewContent(
        StudyUiState(
            isLoading = false,
            deck = previewStudyDeck.copy(cards = emptyList()),
            session = StudySession(cards = emptyList(), steps = emptyList()),
            modelStatus = TtsModelStatus.Ready,
            errorMessage = "This deck has no cards to study.",
        ),
    )
}

@Preview(showBackground = true, name = "Study · Model setup")
@Composable
private fun StudyModelSetupPreview() {
    StudyPreviewContent(previewStudyState(modelStatus = TtsModelStatus.Missing))
}

@Preview(showBackground = true, name = "Study · Card front")
@Composable
private fun StudyCardFrontPreview() {
    StudyPreviewContent(previewStudyState())
}

@Preview(showBackground = true, name = "Study · Card back")
@Composable
private fun StudyCardBackPreview() {
    StudyPreviewContent(previewStudyState(currentStepIndex = 1))
}

@Preview(showBackground = true, name = "Study · Card · Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun StudyCardDarkPreview() {
    StudyPreviewContent(previewStudyState(), darkTheme = true)
}
