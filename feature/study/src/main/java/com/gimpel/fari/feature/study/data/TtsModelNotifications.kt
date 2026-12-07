package com.gimpel.fari.feature.study.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.feature.study.R

object TtsModelNotifications {
    const val PROGRESS_NOTIFICATION_ID = 7_310
    const val RESULT_NOTIFICATION_ID = 7_311
    const val PROGRESS_CHANNEL_ID = "tts_model"
    const val RESULT_CHANNEL_ID = "tts_model_results"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(PROGRESS_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    PROGRESS_CHANNEL_ID,
                    "Voice model",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = "Download and preparation progress for speech models." },
            )
        }
        if (manager.getNotificationChannel(RESULT_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    RESULT_CHANNEL_ID,
                    "Voice model status",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = "Voice model setup results and retry actions." },
            )
        }
    }

    fun foregroundInfo(
        context: Context,
        workerId: java.util.UUID,
        title: String,
        doneBytes: Long,
        totalBytes: Long?,
        detail: String,
    ): ForegroundInfo {
        createChannels(context)
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val contentIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val done = doneBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val total = totalBytes?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
        val notification = NotificationCompat.Builder(context, PROGRESS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(detail)
            .setProgress(total ?: 0, done, total == null)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentIntent)
            .addAction(
                R.drawable.ic_cancel,
                "Cancel",
                WorkManager.getInstance(context).createCancelPendingIntent(workerId),
            )
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    fun showSuccessIfAppIsBackground(context: Context) {
        val lifecycle = ProcessLifecycleOwner.get().lifecycle
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        createChannels(context)
        postTerminalNotification(
            context,
            NotificationCompat.Builder(context, RESULT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle("Voice model ready")
                .setContentText("Kokoro is ready to use offline.")
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setAutoCancel(true)
                .setContentIntent(appPendingIntent(context))
                .build(),
        )
    }

    fun showFailure(context: Context, message: String) {
        createChannels(context)
        val retryIntent = PendingIntent.getBroadcast(
            context,
            2,
            Intent(context, RetryKokoroModelReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        postTerminalNotification(
            context,
            NotificationCompat.Builder(context, RESULT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle("Voice model setup failed")
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setAutoCancel(true)
                .setContentIntent(appPendingIntent(context))
                .addAction(R.drawable.ic_retry, "Retry on Wi-Fi", retryIntent)
                .build(),
        )
    }

    private fun appPendingIntent(context: Context): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            ?: return null
        return PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun postTerminalNotification(context: Context, notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(RESULT_NOTIFICATION_ID, notification) }
    }
}

class RetryKokoroModelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        NotificationManagerCompat.from(context).cancel(TtsModelNotifications.RESULT_NOTIFICATION_ID)
        InstallKokoroModelWork.enqueue(
            context,
            TtsModelDownloadPolicy.UnmeteredOnly,
            ExistingWorkPolicy.REPLACE,
        )
    }
}
