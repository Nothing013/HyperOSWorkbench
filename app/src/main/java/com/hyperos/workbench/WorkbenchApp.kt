package com.hyperos.workbench

import android.app.Application

class WorkbenchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: WorkbenchApp
            private set
    }
}
