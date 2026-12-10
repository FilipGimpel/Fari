package com.gimpel.fari.feature.library.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import kotlinx.coroutines.flow.collect
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun SetupRoute(
    onImport: () -> Unit,
    scannerAvailable: Boolean,
    onScan: () -> Unit,
    onNavigateToLibrary: () -> Unit,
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
    ) { granted -> notificationPermissionGranted = granted }
    val viewModel: SetupViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SetupEffect.NavigateToLibrary -> onNavigateToLibrary()
            }
        }
    }

    if (state.isCheckingLibrary) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else {
        SetupScreen(
            ttsModelStatus = state.ttsModelStatus,
            onImportClick = onImport,
            onDownloadOverMobileData = {
                viewModel.onAction(SetupAction.DownloadTtsModel(TtsModelDownloadPolicy.AnyConnectedNetwork))
            },
            onRetryTtsModel = {
                viewModel.onAction(SetupAction.DownloadTtsModel(TtsModelDownloadPolicy.UnmeteredOnly))
            },
            showNotificationPermissionAction =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermissionGranted,
            onRequestNotificationPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationPermissionGranted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            scannerAvailable = scannerAvailable,
            onScan = onScan,
        )
    }
}
