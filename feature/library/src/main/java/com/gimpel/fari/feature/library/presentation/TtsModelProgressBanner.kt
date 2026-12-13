package com.gimpel.fari.feature.library.presentation

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.gimpel.fari.core.designsystem.FariDimensions
import com.gimpel.fari.core.designsystem.FariTheme
import com.gimpel.fari.core.domain.model.TtsModelStatus

@Composable
internal fun TtsModelProgressBanner(
    status: TtsModelStatus,
    onDownloadOverMobileData: () -> Unit,
    onRetrySetup: () -> Unit,
    showNotificationPermissionAction: Boolean,
    onRequestNotificationPermission: () -> Unit,
) {
    when (status) {
        TtsModelStatus.NoInternetConnection -> NoInternetConnectionBanner()
        TtsModelStatus.WaitingForMobileData -> MobileDataPausedBanner(onDownloadOverMobileData)
        is TtsModelStatus.Failed -> StatusBanner(
            title = "Voice model setup failed",
            detail = status.message,
            action = "Retry setup",
            onAction = onRetrySetup,
            isError = true,
            secondaryAction = "Download over cellular data anyway",
            onSecondaryAction = onDownloadOverMobileData,
        )
        is TtsModelStatus.Downloading -> ProgressBanner(
            stage = "Downloading",
            progress = status.progress,
            showNotificationPermissionAction = showNotificationPermissionAction,
            onRequestNotificationPermission = onRequestNotificationPermission,
        )
        is TtsModelStatus.Preparing -> ProgressBanner(
            stage = "Preparing",
            progress = status.progress,
            showNotificationPermissionAction = showNotificationPermissionAction,
            onRequestNotificationPermission = onRequestNotificationPermission,
        )
        TtsModelStatus.Missing,
        TtsModelStatus.Ready -> Unit
    }
}

@Composable
private fun NoInternetConnectionBanner() {
    val context = LocalContext.current
    BannerCard {
        Column(
            Modifier.fillMaxWidth().padding(FariDimensions.space16),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space12),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.WifiOff,
                    contentDescription = null,
                    modifier = Modifier.size(FariDimensions.iconLarge),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(
                    Modifier.weight(1f).padding(start = FariDimensions.space12),
                    verticalArrangement = Arrangement.spacedBy(FariDimensions.space4),
                ) {
                    Text(
                        "No internet connection",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Connect to Wi-Fi or mobile data to download the voice",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            FilledTonalButton(
                onClick = { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = FariDimensions.space20),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.tertiary,
                ),
            ) {
                Text("Open network settings", modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.Settings, contentDescription = null)
            }
        }
    }
}

@Composable
private fun MobileDataPausedBanner(onDownloadOverMobileData: () -> Unit) {
    BannerCard {
        Column(
            Modifier.fillMaxWidth().padding(FariDimensions.space16),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space12),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.WifiOff,
                    contentDescription = null,
                    modifier = Modifier.size(FariDimensions.iconLarge),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column(
                    Modifier.weight(1f).padding(start = FariDimensions.space12),
                    verticalArrangement = Arrangement.spacedBy(FariDimensions.space4),
                ) {
                    Text(
                        "Voice setup paused",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        "Waiting for Wi-Fi to save mobile data",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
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
                Text("Download with mobile data", modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.FileDownload, contentDescription = null)
            }
        }
    }
}

@Composable
private fun StatusBanner(
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit,
    isError: Boolean = false,
    secondaryAction: String? = null,
    onSecondaryAction: () -> Unit = {},
) {
    BannerCard {
        Column(
            Modifier.fillMaxWidth().padding(FariDimensions.space16),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space4),
        ) {
            Text(
                title,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = onAction) { Text(action) }
            secondaryAction?.let { label ->
                TextButton(onClick = onSecondaryAction) {
                    Text(label)
                    Icon(
                        Icons.Outlined.FileDownload,
                        contentDescription = null,
                        modifier = Modifier.padding(start = FariDimensions.space4),
                    )
                }
            }
        }
    }
}

@Composable
@Preview(showBackground = true)
fun ProgressBannerPreview() {
    FariTheme {
        ProgressBanner(
            stage = "Downloading",
            progress = 0.5f,
            showNotificationPermissionAction = true,
            onRequestNotificationPermission = { },
        )
    }
}

@Composable
@Preview(showBackground = true)
fun PreparingBannerPreview() {
    FariTheme {
        ProgressBanner(
            stage = "Preparing",
            progress = null,
            showNotificationPermissionAction = false,
            onRequestNotificationPermission = { },
        )
    }
}

@Composable
@Preview(showBackground = true)
fun MobileDataPausedBannerPreview() {
    FariTheme { MobileDataPausedBanner(onDownloadOverMobileData = { }) }
}

@Composable
@Preview(showBackground = true)
fun NoInternetConnectionBannerPreview() {
    FariTheme { NoInternetConnectionBanner() }
}

@Composable
@Preview(showBackground = true)
fun FailedBannerPreview() {
    FariTheme {
        StatusBanner(
            title = "Voice model setup failed",
            detail = "The voice model could not be prepared.",
            action = "Retry setup",
            onAction = { },
            isError = true,
            secondaryAction = "Download over cellular data anyway",
            onSecondaryAction = { },
        )
    }
}

@Composable
private fun ProgressBanner(
    stage: String,
    progress: Float?,
    showNotificationPermissionAction: Boolean,
    onRequestNotificationPermission: () -> Unit,
) {
    val progressText = progress?.let { "${(it * 100).toInt()}%" }
    BannerCard {
        Column(
            Modifier.fillMaxWidth().padding(FariDimensions.space16),
            verticalArrangement = Arrangement.spacedBy(FariDimensions.space12),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (progress == null) {
                    CircularProgressIndicator(Modifier.size(FariDimensions.iconLarge), strokeWidth = FariDimensions.space2)
                } else {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(FariDimensions.iconLarge),
                        strokeWidth = FariDimensions.space2,
                    )
                }
                Column(
                    Modifier.weight(1f).padding(start = FariDimensions.space12),
                    verticalArrangement = Arrangement.spacedBy(FariDimensions.space4),
                ) {
                    Text("Setting up voice model", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (progressText == null) "$stage voice model…" else "$stage voice model · $progressText",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (showNotificationPermissionAction) {
                FilledTonalButton(
                    onClick = onRequestNotificationPermission,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = FariDimensions.space20),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.tertiary,
                    ),
                ) {
                    Text("Notify me when completed", modifier = Modifier.weight(1f))
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun BannerCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = FariDimensions.cardElevation),
        content = content,
    )
}
