package com.footballai.app

import android.app.Application
import com.footballai.app.core.CrashLog

class FootballAiApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Installed before anything else so a failure during start-up is recorded too.
        CrashLog.install(this)
        // The rewrite (v2) is the whole app now: it owns its data layer and
        // refreshes its single FotMob-mirror source itself. The old
        // container and provider sync layer are gone.
    }
}
