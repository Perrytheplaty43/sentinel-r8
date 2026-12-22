package com.sentinelr8

import android.app.Application
import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.service.QuickStatus
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.service.SentinelWidgetProvider
import com.sentinelr8.ui.hud.NewUserHints
import com.sentinelr8.ui.map.MapTiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration

class SentinelApp : Application() {

    override fun onCreate() {
        super.onCreate()
        repository = SentinelRepository(applicationContext)
        // Load persisted settings, lockouts and rules before any screen or the service reads them.
        SentinelServiceController.bind(repository)

        NewUserHints.load(this)
        appScope.launch { AppShortcuts.publish(this@SentinelApp) }

        // Home-screen widget: redrawn only when its text changes (a no-op with no widget placed).
        appScope.launch {
            SentinelServiceController.hudState
                .map { QuickStatus.of(it) }
                .distinctUntilChanged()
                .collect { SentinelWidgetProvider.refresh(this@SentinelApp, it) }
        }

        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = Edition.USER_AGENT
        osmConfig.osmdroidBasePath = filesDir
        // filesDir, not cacheDir: the system may purge cacheDir, and every tile would be fetched again.
        osmConfig.osmdroidTileCache = filesDir.resolve("osmdroid/tiles")
        // Keep osmdroid's in-memory tile cache small: the map is a secondary screen, and the
        // scanner (plus the SABRE plugin) must survive alongside a navigation app.
        osmConfig.cacheMapTileCount = 9
        // Bound the on-disk tile cache (osmdroid's default is ~600 MB, and filesDir is never purged
        // by the system): trim to 160 MB once it passes 200 MB.
        osmConfig.tileFileSystemCacheMaxBytes = 200L shl 20
        osmConfig.tileFileSystemCacheTrimBytes = 160L shl 20
        appScope.launch(Dispatchers.IO) { MapTiles.deleteExpired() }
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

    /** Lives as long as the process. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    companion object {
        lateinit var repository: SentinelRepository
            private set
    }
}
