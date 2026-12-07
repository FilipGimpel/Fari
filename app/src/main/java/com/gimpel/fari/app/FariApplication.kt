package com.gimpel.fari.app

import android.app.Application
import com.gimpel.fari.core.di.appModules
import com.gimpel.fari.core.domain.model.TtsModelDownloadPolicy
import com.gimpel.fari.core.domain.usecase.DownloadTtsModelUseCase
import com.gimpel.fari.feature.study.data.TtsModelNotifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.qualifier.named

class FariApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        TtsModelNotifications.createChannels(this)
        val koin = startKoin {
            androidContext(this@FariApplication)
            modules(appModules)
        }.koin
        val applicationScope = koin.get<CoroutineScope>(named("applicationScope"))
        val downloadTtsModel = koin.get<DownloadTtsModelUseCase>()
        applicationScope.launch {
            try {
                downloadTtsModel(TtsModelDownloadPolicy.UnmeteredOnly)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Scheduling failures are exposed through the model status flow.
            }
        }
    }
}
