package com.gimpel.fari.app

import android.app.Application
import com.gimpel.fari.core.di.appModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class FariApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@FariApplication)
            modules(appModules)
        }
    }
}
