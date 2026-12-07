package com.gimpel.fari.feature.library.presentation

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gimpel.fari.core.designsystem.FariDimensions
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
        TtsModelStatus.WaitingForWifi -> StatusBanner(
            title = "Offline voice engine required (400 MB)",
            detail = "Waiting for Wi-Fi to download.",
            action = "Download over mobile data",
            onAction = onDownloadOverMobileData,
        )
        is TtsModelStatus.Failed -> StatusBanner(
            title = "Voice model setup failed",
            detail = status.message,
            action = "Retry setup",
            onAction = onRetrySetup,
            isError = true,
            secondaryAction = "Download over mobile data",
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
                TextButton(onClick = onSecondaryAction) { Text(label) }
            }
        }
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
                    Text("Setting up voice model", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (progressText == null) "$stage voice model…" else "$stage voice model · $progressText",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (showNotificationPermissionAction) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FilledTonalButton(
                    onClick = onRequestNotificationPermission,
                    modifier = Modifier.fillMaxWidth().height(FariDimensions.importButtonHeight),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = FariDimensions.space16),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.tertiary,
                    ),
                ) {
                    Icon(Icons.Outlined.NotificationsActive, contentDescription = null)
                    Spacer(Modifier.width(FariDimensions.space8))
                    Text("Notify me when completed", modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun BannerCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(FariDimensions.borderWidth, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = FariDimensions.cardElevation),
        content = content,
    )
}
