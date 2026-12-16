package com.example.tvbrave

import android.app.Application
import com.example.tvbrave.adblock.AdBlocker
import com.example.tvbrave.data.db.AppDatabase

/**
 * Wires up singletons eagerly so first-use latency on the TV box is low.
 */
class TvBraveApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppDatabase.get(this)
        AdBlocker.get(this)
    }

    companion object {
        lateinit var instance: TvBraveApp
            private set
    }
}
