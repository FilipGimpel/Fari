package com.gimpel.fari.feature.study.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.gimpel.fari.feature.study.R

internal object TtsGenerationNotifications {
    private const val CHANNEL_ID = "tts_generation"
    private const val NOTIFICATION_ID = 7_312

    fun foregroundInfo(
        context: Context,
        deckName: String,
        completedSegments: Int,
        totalSegments: Int,
    ): ForegroundInfo {
        createChannel(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                3,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val progress = completedSegments.coerceAtLeast(0)
        val total = totalSegments.coerceAtLeast(0)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(deckName)
            .setContentText("Generating audio · $progress / $total segments")
            .setProgress(total, progress.coerceAtMost(total), total == 0)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentIntent)
            .build()
        val serviceType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            else -> null
        }
        return if (serviceType == null) {
            ForegroundInfo(NOTIFICATION_ID, notification)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification, serviceType)
        }
    }

    private fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Deck audio generation", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Speech generation progress for imported decks." },
            )
        }
    }
}
