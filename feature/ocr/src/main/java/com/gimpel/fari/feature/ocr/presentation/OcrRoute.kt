package com.gimpel.fari.feature.ocr.presentation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentSender
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gimpel.fari.core.designsystem.FariDimensions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.tasks.await
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun OcrRoute(onNavigateBack: () -> Unit) {
    val viewModel: OcrViewModel = koinViewModel()
    val scanner: GmsDocumentScanner = koinInject()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val launchFailure = readSendIntentException(result.data)
        if (launchFailure != null) {
            viewModel.onScannerFailed(launchFailure)
        } else if (result.resultCode == Activity.RESULT_OK) {
            val imageLocations = GmsDocumentScanningResult
                .fromActivityResultIntent(result.data)
                ?.pages
                .orEmpty()
                .map { page -> page.imageUri.toString() }

            if (imageLocations.isEmpty()) {
                viewModel.onScannerFailed(IllegalStateException("The scanner did not return a page. Please try again."))
            } else {
                viewModel.onPagesCaptured(imageLocations)
            }
        } else {
            viewModel.onScannerCancelled()
        }
    }

    val launchScanner: suspend (Long) -> Unit = { requestId ->
        val activity = context.findActivity()
        if (activity == null) {
            viewModel.onScannerLaunchFailed(
                requestId,
                IllegalStateException("The document scanner is unavailable right now."),
            )
        } else {
            try {
                val intentSender = scanner.getStartScanIntent(activity).await()
                if (viewModel.isScannerLaunchPending(requestId)) {
                    scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    viewModel.onScannerLaunchAccepted(requestId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                viewModel.onScannerLaunchFailed(requestId, error)
            }
        }
    }
    val currentLaunchScanner by rememberUpdatedState(launchScanner)
    val currentNavigateBack by rememberUpdatedState(onNavigateBack)

    LaunchedEffect(viewModel) {
        viewModel.onScreenStarted()
        viewModel.scannerLaunchRequest.collectLatest { request ->
            if (request != null) currentLaunchScanner(request.id)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                OcrEffect.NavigateBack -> currentNavigateBack()
            }
        }
    }

    BackHandler(onBack = viewModel::onBack)
    OcrScreen(
        uiState = uiState,
        onBack = viewModel::onBack,
        onRetry = viewModel::onRetry,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OcrScreen(
    uiState: OcrUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Scan text") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(contentPadding).padding(FariDimensions.space24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (uiState.errorMessage == null) {
                CircularProgressIndicator()
                Spacer(Modifier.height(FariDimensions.space16))
                Text(if (uiState.isProcessing) "Reading the page…" else "Opening document scanner…")
            } else {
                Text(uiState.errorMessage, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(FariDimensions.space16))
                Button(onClick = onRetry) { Text("Try again") }
                TextButton(onClick = onBack) { Text("Back to library") }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun readSendIntentException(intent: Intent?): IntentSender.SendIntentException? {
    if (intent == null) return null
    @Suppress("DEPRECATION")
    return intent.getSerializableExtra(
        ActivityResultContracts.StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION,
    ) as? IntentSender.SendIntentException
}
