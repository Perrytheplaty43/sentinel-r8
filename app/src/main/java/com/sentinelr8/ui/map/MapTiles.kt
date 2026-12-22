package com.sentinelr8.ui.map

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.sentinelr8.Edition
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.util.MapTileIndex

/** Where map tiles come from and how long they are kept, following the provider's terms. */
object MapTiles {
    private const val TAG = "MapTiles"
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    /** No tile is kept longer than this, whatever the server's cache headers allow. */
    const val MAX_AGE_MS = 30 * DAY_MS

    /** False when this build was made without the map key it needs: the map stays black. */
    val isConfigured: Boolean get() = !Edition.USES_STADIA_TILES || Edition.STADIA_API_KEY.isNotEmpty()

    /** Stadia's style is dark already; the OSM tiles are recoloured. */
    val needsDarkFilter: Boolean get() = !Edition.USES_STADIA_TILES

    fun source(): ITileSource =
        if (Edition.USES_STADIA_TILES) StadiaTileSource(Edition.STADIA_API_KEY) else TileSourceFactory.MAPNIK

    fun stadiaUrl(z: Int, x: Int, y: Int, apiKey: String): String =
        "https://tiles.stadiamaps.com/tiles/alidade_smooth_dark/$z/$x/$y@2x.png?api_key=$apiKey"

    /**
     * Stadia allows keeping a tile for as long as its cache headers say, or 7 days without any.
     * osmdroid stores exactly that expiry, but goes on showing an expired tile and only deletes for
     * space, so expired tiles are deleted here. Call off the main thread, before a map is open.
     */
    fun deleteExpired(nowMs: Long = System.currentTimeMillis()) {
        if (!Edition.USES_STADIA_TILES) return
        val file = Configuration.getInstance().osmdroidTileCache.resolve(SqlTileWriter.DATABASE_FILENAME)
        if (!file.isFile) return
        runCatching {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.delete("tiles", "expires < ?", arrayOf(nowMs.toString()))
                val latest = (nowMs + MAX_AGE_MS).toString()
                db.execSQL("UPDATE tiles SET expires = ? WHERE expires > ?", arrayOf(latest, latest))
            }
        }.onFailure { Log.w(TAG, "Expired tiles were not deleted", it) }
    }

    /** Removes every stored map image (they show where the driver has been). Call off the main thread. */
    fun deleteAll() {
        val file = Configuration.getInstance().osmdroidTileCache.resolve(SqlTileWriter.DATABASE_FILENAME)
        if (!file.isFile) return
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { it.delete("tiles", null, null) }
    }

    private class StadiaTileSource(private val apiKey: String) : OnlineTileSourceBase(
        "stadia-alidade-smooth-dark", 0, 20, 512, ".png",
        arrayOf("https://tiles.stadiamaps.com/tiles/alidade_smooth_dark/"),
        MapAttribution.TEXT,
        TileSourcePolicy(
            2,
            TileSourcePolicy.FLAG_NO_BULK or TileSourcePolicy.FLAG_NO_PREVENTIVE or
                TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL
        )
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String = stadiaUrl(
            MapTileIndex.getZoom(pMapTileIndex), MapTileIndex.getX(pMapTileIndex), MapTileIndex.getY(pMapTileIndex), apiKey
        )
    }
}

/** The credit the map must show, each part linking to its owner. */
object MapAttribution {
    val PARTS = listOf(
        "© Stadia Maps" to "https://stadiamaps.com/",
        "© OpenMapTiles" to "https://openmaptiles.org/",
        "© OpenStreetMap" to "https://www.openstreetmap.org/copyright"
    )
    val TEXT = PARTS.joinToString(" ") { it.first }
}
