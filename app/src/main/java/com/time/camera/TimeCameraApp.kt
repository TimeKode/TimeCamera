package com.time.camera

import android.app.Application

/**
 * Application entry point for Time Camera.
 * Holds app-scoped singletons initialized lazily to keep cold-start latency minimal.
 */
class TimeCameraApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        @Volatile
        private var instance: TimeCameraApp? = null

        fun getInstance(): TimeCameraApp =
            instance ?: throw IllegalStateException("TimeCameraApp has not been initialized.")
    }
}
