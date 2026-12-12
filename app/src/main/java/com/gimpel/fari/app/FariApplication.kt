package com.gimpel.fari.app

import android.app.Application
import android.content.pm.ApplicationInfo
import com.gimpel.fari.core.di.appModules
import com.gimpel.fari.feature.study.data.TtsModelNotifications
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import timber.log.Timber

class FariApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Timber.plant(Timber.DebugTree())
        }
        TtsModelNotifications.createChannels(this)
        startKoin {
            androidContext(this@FariApplication)
            modules(appModules)
        }
    }
}
