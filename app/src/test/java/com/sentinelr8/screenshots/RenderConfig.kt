package com.sentinelr8.screenshots

/** One phone, one orientation, one font size. Sizes in dp; the insets are what a phone's bars take. */
class RenderConfig(
    val id: String,
    val widthDp: Int,
    val heightDp: Int,
    val dpi: Int,
    val fontScale: Float = 1f,
    /** Status bar. */
    val top: Int,
    /** Gesture handle, or three-button bar on the small phone. */
    val bottom: Int,
    /** Camera cutout beside a landscape screen. */
    val left: Int = 0
) {
    val isLandscape: Boolean get() = widthDp > heightDp

    /** Resource qualifiers in the order Android wants them. */
    val qualifiers: String
        get() = "w${widthDp}dp-h${heightDp}dp-${if (isLandscape) "land" else "port"}-night-${dpi}dpi"

    override fun toString() = id
}

/**
 * The phones a state is rendered on. Each state names one of the sets below; `-Pmatrix=full` renders
 * every state on every phone instead.
 */
object Configs {
    /** Pixel 10a-like: 412 x 915 dp at 420 dpi, gesture navigation. The bar heights are typical, not measured. */
    val PHONE = RenderConfig("phone", 412, 915, 420, top = 48, bottom = 24)
    val PHONE_LAND = RenderConfig("phone-land", 915, 412, 420, top = 28, bottom = 24, left = 48)
    val PHONE_F130 = RenderConfig("phone-f130", 412, 915, 420, 1.3f, top = 48, bottom = 24)
    val PHONE_F200 = RenderConfig("phone-f200", 412, 915, 420, 2f, top = 48, bottom = 24)
    val PHONE_LAND_F130 = RenderConfig("phone-land-f130", 915, 412, 420, 1.3f, top = 28, bottom = 24, left = 48)
    val PHONE_LAND_F200 = RenderConfig("phone-land-f200", 915, 412, 420, 2f, top = 28, bottom = 24, left = 48)
    /** An old small phone with three-button navigation: the least room there is. */
    val SMALL = RenderConfig("small", 360, 640, 320, top = 24, bottom = 48)
    val SMALL_LAND = RenderConfig("small-land", 640, 360, 320, top = 24, bottom = 48)
    val SMALL_F130 = RenderConfig("small-f130", 360, 640, 320, 1.3f, top = 24, bottom = 48)
    val SMALL_F200 = RenderConfig("small-f200", 360, 640, 320, 2f, top = 24, bottom = 48)

    /** One look at a state that differs from another only in a detail. */
    val ONE = listOf(PHONE)
    /** States a driver sees: upright and sideways. */
    val DRIVE = listOf(PHONE, PHONE_LAND)
    /** Pages that are read, not glanced at. */
    val READ = listOf(PHONE, PHONE_F200, SMALL)
    /** The states every design decision has to survive. */
    val KEY = listOf(PHONE, PHONE_LAND, PHONE_F130, PHONE_F200, SMALL, SMALL_LAND)
    val FULL = listOf(
        PHONE, PHONE_LAND, PHONE_F130, PHONE_F200, PHONE_LAND_F130, PHONE_LAND_F200,
        SMALL, SMALL_LAND, SMALL_F130, SMALL_F200
    )
}

/** One screen in one state, on each phone of [configs]. File names are `<screen>__<state>__<config>.png`. */
class Shot(
    val screen: String,
    val state: String,
    val configs: List<RenderConfig> = Configs.ONE,
    val draw: Stage.() -> Unit
)

/** One render: what a parameterized test runs. [toString] is its name in the test report. */
class Render(val shot: Shot, val config: RenderConfig) {
    /** [part] tells apart several pictures of one state, e.g. pages of a scrolled list. */
    fun fileName(part: String? = null) =
        "${shot.screen}__${shot.state}${part?.let { "-$it" }.orEmpty()}__${config.id}.png"

    override fun toString() = fileName().removeSuffix(".png")
}

object Renders {
    /**
     * The renders to run: [shots] on their phones, less what `-Pshots` leaves out. `-Pshots` takes
     * comma-separated parts of a name (`hud__alert`), with `*` for anything (`hud__*__small`).
     */
    fun of(shots: List<Shot>): List<Array<Any>> {
        val full = System.getProperty("render.matrix") == "full"
        val wanted = System.getProperty("render.shots").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return shots
            .also { all -> all.groupBy { it.screen to it.state }.forEach { (k, v) -> check(v.size == 1) { "Two shots named $k" } } }
            .flatMap { shot -> (if (full) Configs.FULL else shot.configs).map { Render(shot, it) } }
            .filter { r -> wanted.isEmpty() || wanted.any { matches(it, r.toString()) } }
            .map { arrayOf(it) }
    }

    internal fun matches(pattern: String, name: String): Boolean =
        if ('*' in pattern) Regex(pattern.split('*').joinToString(".*") { Regex.escape(it) }).matches(name)
        else pattern in name
}
