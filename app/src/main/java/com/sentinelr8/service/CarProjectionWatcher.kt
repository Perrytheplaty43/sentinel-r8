package com.sentinelr8.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer

/**
 * Tells the HUD whether Android Auto is projecting (Android Auto mode, opt-in). Uses the public
 * CarConnection signal from the Android Auto app; works without Sentinel being a car app.
 */
internal class CarProjectionWatcher(context: Context, private val onChange: (Boolean) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private val appContext = context.applicationContext
    private var live: LiveData<Int>? = null
    private val observer = Observer<Int> { type -> onChange(type == CarConnection.CONNECTION_TYPE_PROJECTION) }

    fun start() = main.post {
        if (live != null) return@post
        runCatching {
            live = CarConnection(appContext).type.also { it.observeForever(observer) }
        }.onFailure { Log.w(TAG, "CarConnection unavailable", it) }
    }

    fun stop() = main.post {
        live?.removeObserver(observer)
        live = null
        onChange(false)
    }

    companion object {
        private const val TAG = "CarProjection"
    }
}
