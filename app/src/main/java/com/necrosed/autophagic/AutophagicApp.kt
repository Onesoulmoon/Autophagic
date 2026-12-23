package com.necrosed.autophagic

import android.app.Application

class AutophagicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}
