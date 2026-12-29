package com.pixo.companion

import android.app.Application
import com.pixo.companion.core.AppContainer

class PixoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
