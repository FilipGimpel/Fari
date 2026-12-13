package com.gimpel.fari.app

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.work.Configuration
import com.gimpel.fari.core.di.appModules
import com.gimpel.fari.core.domain.repository.TtsGenerationRepository
import com.gimpel.fari.feature.study.data.TtsGenerationWorkerFactory
import com.gimpel.fari.feature.study.data.TtsModelNotifications
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class FariApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration by lazy {
        Configuration.Builder()
            .setWorkerFactory(TtsGenerationWorkerFactory())
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Timber.plant(Timber.DebugTree())
        }
        TtsModelNotifications.createChannels(this)
        val koin = startKoin {
            androidContext(this@FariApplication)
            modules(appModules)
        }.koin
        koin.get<TtsGenerationRepository>()
    }
}
