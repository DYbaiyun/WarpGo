package com.iknalos.warpgo

import android.app.Application

class WarpGoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeManager.applySaved(this)
    }
}
