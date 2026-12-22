package com.sentinelr8.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.sentinelr8.ui.map.MapTiles
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.util.MapTileIndex

/**
 * A drawn map of Cedar Hollow, so the map screen can be judged without a network, a map key or
 * anybody's real streets: a highway, a creek and a street grid, in the colours of the map each
 * edition uses. The tiles go into osmdroid's own cache, and it finds them as if it had fetched them.
 */
object DemoTiles {
    private val dark get() = !MapTiles.needsDarkFilter

    /** One cache per test process: osmdroid keeps its cache file open from one map to the next. */
    val directory: File by lazy { Files.createTempDirectory("render-tiles").toFile() }
    private var ready = false

    /** Fills the cache around the demo position, at the zoom the map opens on. */
    fun install() {
        if (ready) return
        Configuration.getInstance().osmdroidTileCache = directory
        val source = MapTiles.source()
        val writer = SqlTileWriter()
        for (zoom in listOf(4, 5, 15, 16)) {
            val (cx, cy) = tileOf(zoom)
            val reach = if (zoom < 10) 4 else 7
            for (x in floor(cx).toInt() - reach..floor(cx).toInt() + reach) for (y in floor(cy).toInt() - reach..floor(cy).toInt() + reach) {
                if (y < 0 || y >= 1 shl zoom || x < 0) continue
                writer.saveFile(source, MapTileIndex.getTileIndex(zoom, x, y), ByteArrayInputStream(tile(zoom, x, y, source.tileSizePixels)), Long.MAX_VALUE)
            }
        }
        ready = true
    }

    private fun tileOf(zoom: Int): Pair<Double, Double> {
        val n = 2.0.pow(zoom)
        val lat = Math.toRadians(DemoData.LAT)
        return (DemoData.LON + 180) / 360 * n to (1 - asinh(tan(lat)) / PI) / 2 * n
    }

    private fun tile(zoom: Int, x: Int, y: Int, size: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val (cx, cy) = tileOf(zoom)
        // Units are zoom-15 tiles from the demo position; one is about 940 m.
        val scale = 2f.pow(zoom - 15) * size
        val canvas = Canvas(bitmap)
        canvas.translate(((cx - x) * size).toFloat(), ((cy - y) * size).toFloat())
        draw(canvas, scale, roads = zoom >= 10)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** Draws the place with the demo position at the canvas origin and [scale] pixels to a zoom-15 tile. */
    fun draw(canvas: Canvas, scale: Float, roads: Boolean = true, dark: Boolean = this.dark) {
        canvas.drawColor(if (dark) Color.rgb(24, 26, 28) else Color.rgb(242, 239, 233))
        if (!roads) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        fun line(color: Int, width: Float, path: Path) { paint.color = color; paint.strokeWidth = width * scale; canvas.drawPath(path, paint) }

        paint.style = Paint.Style.FILL
        paint.color = if (dark) Color.rgb(28, 36, 30) else Color.rgb(200, 224, 190)
        canvas.drawRect(-1.9f * scale, 0.6f * scale, -0.9f * scale, 1.7f * scale, paint)
        canvas.drawRect(0.8f * scale, -2.6f * scale, 1.7f * scale, -1.9f * scale, paint)
        paint.style = Paint.Style.STROKE

        line(if (dark) Color.rgb(30, 42, 54) else Color.rgb(170, 211, 223), 0.09f, Path().apply {
            for (i in -80..80) { val v = i / 10f; val px = (1.4f + 0.35f * sin(v * 1.3f)) * scale; if (i == -80) moveTo(px, v * scale) else lineTo(px, v * scale) }
        })
        val street = if (dark) Color.rgb(44, 47, 50) else Color.WHITE
        for (i in -16..16) {
            // An uneven grid looks like a town; an even one like graph paper.
            val at = i * 0.42f + 0.08f * sin(i * 2.1f)
            val width = if (i % 4 == 0) 0.045f else 0.022f
            line(street, width, Path().apply { moveTo(at * scale, -8 * scale); lineTo(at * scale, 8 * scale) })
            line(street, width, Path().apply { moveTo(-8 * scale, at * scale); lineTo(8 * scale, at * scale) })
        }
        // Highway 9: through the demo position, 20 degrees east of north.
        val t = tan(Math.toRadians(20.0)).toFloat()
        val highway = Path().apply { moveTo(-8 * t * scale, 8 * scale); lineTo(8 * t * scale, -8 * scale) }
        line(if (dark) Color.rgb(70, 74, 78) else Color.rgb(217, 145, 80), 0.085f, highway)
        line(if (dark) Color.rgb(92, 97, 102) else Color.rgb(249, 178, 100), 0.06f, highway)
    }
}
