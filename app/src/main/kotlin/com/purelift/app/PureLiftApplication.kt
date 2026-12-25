package com.purelift.app

import android.app.Application
import com.purelift.app.crash.CrashTracker

class PureLiftApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (CrashTracker.isCrashProcess(this)) {
            return
        }
        CrashTracker.install(this, BuildConfig.SENTRY_DSN)
        container = AppContainer(this)
    }
}
