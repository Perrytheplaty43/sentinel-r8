package com.sentinelr8

import android.app.Application
import com.sentinelr8.data.SentinelRepository
import org.osmdroid.config.Configuration

class SentinelApp : Application() {

    override fun onCreate() {
        super.onCreate()
        repository = SentinelRepository(applicationContext)

        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = packageName
        osmConfig.osmdroidBasePath = filesDir
        osmConfig.osmdroidTileCache = cacheDir.resolve("osmdroid")
    }

    companion object {
        lateinit var repository: SentinelRepository
            private set
    }
}
