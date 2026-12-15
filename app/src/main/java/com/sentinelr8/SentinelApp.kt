package com.sentinelr8

import android.app.Application
import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.service.SentinelServiceController
import org.osmdroid.config.Configuration

class SentinelApp : Application() {

    override fun onCreate() {
        super.onCreate()
        repository = SentinelRepository(applicationContext)
        // Load persisted settings, lockouts and rules before any screen or the service reads them.
        SentinelServiceController.bind(repository)

        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = "SentinelR8/1.0 ($packageName)"
        osmConfig.osmdroidBasePath = filesDir
        // filesDir, not cacheDir: the system may purge cacheDir, which defeats offline map use.
        osmConfig.osmdroidTileCache = filesDir.resolve("osmdroid/tiles")
    }

    companion object {
        lateinit var repository: SentinelRepository
            private set
    }
}
