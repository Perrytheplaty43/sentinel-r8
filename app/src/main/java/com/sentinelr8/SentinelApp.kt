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
        // Keep osmdroid's in-memory tile cache small: the map is a secondary screen, and the
        // scanner (plus the SABRE plugin) must survive alongside a navigation app.
        osmConfig.cacheMapTileCount = 9
    }

    /**
     * Field data (Dec 16-17): Sentinel reached ~405 MB RSS and the SABRE plugin was killed by the
     * low-memory killer five times while navigating. Release what can be rebuilt.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_RUNNING_LOW) {
            runCatching { org.osmdroid.tileprovider.BitmapPool.getInstance().clearBitmapPool() }
            com.sentinelr8.domain.signatures.SignatureMatcher.trimCache()
        }
    }

    companion object {
        lateinit var repository: SentinelRepository
            private set
    }
}
