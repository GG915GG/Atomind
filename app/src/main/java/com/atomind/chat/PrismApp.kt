package com.atomind.chat

import android.app.Application
import com.atomind.chat.data.model.DsCatalog

class AtomindApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        // 1.5k model capability entries; parse off the main thread so first frame stays fast.
        Thread({ DsCatalog.init(this) }, "atomind-catalog").start()
    }

    companion object {
        lateinit var instance: AtomindApp
            private set
    }
}
