package com.sentinelr8.screenshots

import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets as PlatformInsets
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.sentinelr8.R
import com.sentinelr8.SentinelRootApp
import com.sentinelr8.SentinelTab
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.theme.SentinelTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import org.osmdroid.views.MapView
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.HardwareRenderingScreenshot
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/**
 * The phone a [Shot] is drawn on. A shot puts something on screen ([app], [show]), may touch it
 * through [compose], and takes one or more pictures ([snap]).
 *
 * Animations run on Compose's test clock, which moves only when told to. [show] leaves it at
 * [SETTLE_MS], so a looping animation is always caught at the same point of its loop.
 */
class Stage(val compose: ComposeTestRule, val render: Render) : AutoCloseable {
    val config: RenderConfig get() = render.config
    val context: Application get() = RuntimeEnvironment.getApplication()

    private var controller: ActivityController<ComponentActivity>? = null
    val activity: ComponentActivity get() = checkNotNull(controller) { "Nothing is on screen yet" }.get()
    private var hasCompose = false

    /**
     * Off for a screen that Compose never calls idle here: several text fields in one dialog ask for a new
     * layout for ever. The clock and the main thread still run, and the picture comes out right.
     */
    var settles = true

    /** The whole app on [tab], frame and navigation included, as it looks in the state [hud]. */
    internal fun app(
        hud: SentinelHudState,
        tab: SentinelTab = SentinelTab.HUD,
        atMs: Long = SETTLE_MS,
        /** Drawn after the app: a dialog or sheet that is opened by hand. */
        over: @Composable () -> Unit = {}
    ) {
        RenderEnvironment.use(hud)
        val state = mutableStateOf(hud)
        show(atMs) {
            SentinelRootApp(onKeepScreenOnChanged = {}, hudStates = state, initialTab = tab)
            over()
        }
    }

    fun show(atMs: Long = SETTLE_MS, content: @Composable () -> Unit) {
        openActivity()
        compose.mainClock.autoAdvance = false
        activity.setContent { SentinelTheme(content) }
        hasCompose = true
        // In small steps, each waiting for work on other threads: a few screens read a file or the
        // database there, and get their answer in the first steps, long before the picture is taken.
        val steps = (atMs / STEP_MS).toInt()
        repeat(steps) { i ->
            pass(STEP_MS)
            if (i < STEPS_WITH_WORK) finishBackgroundWork()
        }
        fitNewWindows()
        // ReadinessNotice and the like count in seconds: finish on the exact time asked for.
        pass(atMs - steps * STEP_MS)
    }

    /** An empty screen for things that are not Compose: the widget, notifications, the overlay's backdrop. */
    fun showView(build: (ComponentActivity) -> View) {
        openActivity()
        activity.setContentView(build(activity))
        idle()
    }

    private fun openActivity() {
        val info = ActivityInfo().apply {
            name = ComponentActivity::class.java.name
            packageName = context.packageName
            applicationInfo = context.applicationInfo
            theme = R.style.Theme_SentinelR8
            flags = ActivityInfo.FLAG_HARDWARE_ACCELERATED
        }
        shadowOf(context.packageManager).addOrUpdateActivity(info)
        controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
        fitNewWindows()
    }

    /** Closes the app. One left open stays in memory, about 3 MB for each picture. */
    override fun close() {
        controller?.close()
        controller = null
        // Closing changes Compose state, and Compose queues one message about it. Robolectric would throw that
        // message away before the next picture, while Compose still counts on it and never sends another.
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Lets [ms] pass on the animation clock. */
    fun pass(ms: Long) {
        if (ms > 0) compose.mainClock.advanceTimeBy(ms)
        idle()
    }

    fun idle() {
        // Without Compose on screen, waitForIdle looks for it for two seconds.
        if (hasCompose && settles) compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Touches the screen and lets the result settle. A dialog that opens is part of the next picture. */
    fun act(settleMs: Long = 1_000, block: ComposeTestRule.() -> Unit) {
        compose.block()
        pass(STEP_MS)
        fitNewWindows()
        repeat(STEPS_WITH_WORK) {
            finishBackgroundWork()
            pass(STEP_MS)
        }
        pass(settleMs - (STEPS_WITH_WORK + 1) * STEP_MS)
    }

    /** [act] that must open a dialog, sheet or menu: a picture named after one never shows the page without it. */
    fun open(block: ComposeTestRule.() -> Unit) {
        val before = windows().size
        act(block = block)
        check(windows().size > before) { "$render: nothing opened" }
    }

    /**
     * Waits until the coroutine workers (Dispatchers.IO and Default) have nothing left to do, so that a
     * picture never depends on how fast this PC is.
     */
    private fun finishBackgroundWork() {
        repeat(WORK_TRIES) {
            shadowOf(Looper.getMainLooper()).idle()
            // "... Worker States {CPU = 0, blocking = 0, ...}, running workers queues = [], global CPU queue size = 0, ..."
            val state = workers.toString()
            check("Worker States" in state) { "kotlinx.coroutines describes its workers differently now: $state" }
            if (!BUSY.containsMatchIn(state)) return
            Thread.sleep(1)
        }
        error("Background work never ended: $workers")
    }

    /** Writes the picture: every window of the app, bottom to top, then the phone's own bars. */
    @OptIn(ExperimentalRoborazziApi::class)
    fun snap(part: String? = null, barColor: Int = Color.WHITE) {
        idle()
        fitDialogs()
        val picture = picture()
        drawSystemBars(Canvas(picture), barColor)
        val folder: String = System.getProperty("render.dir") ?: "build/outputs/roborazzi/unknown"
        picture.captureRoboImage(
            File(folder, render.fileName(part)),
            RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(outputDirectoryPath = folder))
        )
    }

    /**
     * Pictures of a long page from top to bottom, `-01`, `-02`, ..., each starting a little before the
     * last one ended. A page that fits on the screen gives one.
     */
    fun snapPages() {
        for (page in 1..MAX_PAGES) {
            snap("%02d".format(page))
            if (!scrollDown(page().size.height * 0.85f)) return
        }
        error("$render is longer than $MAX_PAGES pages")
    }

    /**
     * Brings [text] to the top of the page. Compose's own performScrollTo waits for an animation, so
     * with the clock stopped it never returns.
     */
    fun scrollTo(text: String) {
        while (compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()) {
            check(scrollDown(page().size.height * 0.6f)) { "\"$text\" is nowhere on this page: see UiText" }
        }
        val top = compose.onAllNodesWithText(text)[0].fetchSemanticsNode().positionInRoot.y - page().positionInRoot.y
        scrollDown(top - px(24))
    }

    /** Moves a row of chips to its end. */
    fun scrollChips() {
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))[0]
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(10_000f, 0f) }
        pass(SCROLL_MS)
    }

    private fun page() = compose.onAllNodes(verticalList)[0].fetchSemanticsNode()

    /** False when the page was at its end already. */
    private fun scrollDown(by: Float): Boolean {
        val before = page().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onAllNodes(verticalList)[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, by) }
        pass(SCROLL_MS)
        return page().config[SemanticsProperties.VerticalScrollAxisRange].value() != before
    }

    /**
     * Lets the map fetch its tiles. It asks for them while drawing and gets them from other threads,
     * so this draws and waits until none is missing.
     */
    fun drawMap() {
        val map = checkNotNull(windows().firstNotNullOfOrNull { find(it) { v -> v is MapView } }) { "No map on screen" } as MapView
        repeat(MAP_TRIES) {
            draw(activity.window.decorView)
            Thread.sleep(REAL_PAUSE_MS)
            idle()
            map.invalidate()
            val tiles = map.overlayManager.tilesOverlay.tileStates
            if (it > 2 && tiles.isDone && tiles.total > 0 && tiles.upToDate == tiles.total) return
        }
        val tiles = map.overlayManager.tilesOverlay.tileStates
        error("The map has only ${tiles.upToDate} of ${tiles.total} tiles")
    }

    private fun find(view: View, wanted: (View) -> Boolean): View? =
        if (wanted(view)) view else (view as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it), wanted) } }

    fun px(dp: Int): Int = Math.round(dp * config.dpi / 160f)

    fun picture(): Bitmap {
        val root = activity.window.decorView
        val out = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)
        windows().forEach { view ->
            val params = view.layoutParams as? WindowManager.LayoutParams
            // The dimming behind a dialog is the window manager's work, so no view draws it.
            if (params != null && params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                canvas.drawColor(Color.argb((params.dimAmount * 255).toInt(), 0, 0, 0))
            }
            // Robolectric leaves every window in the top left corner; its gravity says where it belongs.
            val at = Rect()
            val area = if (isDialog(view)) dialogArea() else Rect(0, 0, out.width, out.height)
            Gravity.apply(params?.gravity?.takeIf { it != 0 } ?: Gravity.CENTER, view.width, view.height, area, params?.x ?: 0, params?.y ?: 0, at)
            canvas.drawBitmap(draw(view), at.left.toFloat(), at.top.toFloat(), null)
        }
        return out
    }

    private fun windows(): List<View> = WindowInspector.getGlobalWindowViews().filter { it.width > 0 && it.height > 0 && it.isShown }

    private fun isDialog(view: View) = view.getTag(R.id.widget_body) == true ||
        (view.layoutParams as? WindowManager.LayoutParams)?.let {
            it.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0 && it.width == ViewGroup.LayoutParams.WRAP_CONTENT
        } == true

    private fun dialogArea(): Rect = activity.window.decorView.let { Rect(px(config.left), px(config.top), it.width, it.height - px(config.bottom)) }

    /**
     * Gives dialogs the size Android would: no wider than its preferred dialog width while the content fits,
     * and clear of the bars. Robolectric's window manager offers them the whole display.
     */
    private fun fitDialogs() {
        val dialogs = windows().filter(::isDialog)
        val id = context.resources.getIdentifier("config_prefDialogWidth", "dimen", "android")
        val area = dialogArea()
        for (view in dialogs) {
            view.measure(
                View.MeasureSpec.makeMeasureSpec(context.resources.getDimensionPixelSize(id), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(area.height(), View.MeasureSpec.AT_MOST)
            )
            view.setTag(R.id.widget_body, true)
            val params = view.layoutParams as WindowManager.LayoutParams
            params.width = view.measuredWidth
            params.height = view.measuredHeight
            activity.windowManager.updateViewLayout(view, params)
        }
        if (dialogs.isNotEmpty()) pass(STEP_MS)
    }

    /** Through Android's hardware pipeline, so shadows, layers and blurs come out as on a phone. */
    private fun draw(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        ReflectionHelpers.callStaticMethod<Unit>(
            HardwareRenderingScreenshot::class.java, "takeScreenshot",
            ClassParameter.from(View::class.java, view), ClassParameter.from(Bitmap::class.java, bitmap)
        )
        return bitmap
    }

    /** Gives each window the space a phone's bars take: Robolectric has no bars of its own. */
    private fun fitNewWindows() {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(config.top), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(config.bottom)))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(px(config.left), 0, 0, 0))
            .build()
        val screen = activity.window.decorView
        windows().filter { it === screen || it.height >= screen.height * 9 / 10 }.forEach { root ->
            val content = root.findViewById<ViewGroup>(android.R.id.content) ?: root
            if (content.getTag(R.id.widget_root) != null) return@forEach
            content.setTag(R.id.widget_root, true)
            ViewCompat.setOnApplyWindowInsetsListener(content) { _, _ -> insets }
            content.requestApplyInsets()
        }
        idle()
    }

    /** A clock, a battery and the navigation handle, so a picture reads as a phone and shows what they cover. */
    private fun drawSystemBars(canvas: Canvas, color: Int) {
        val d = config.dpi / 160f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val side = (if (config.left > 0) config.left + 8 else 24) * d
        val mid = config.top * d / 2 + (if (config.top > 40) 4 * d else 0f)
        paint.textSize = 14 * d
        paint.isFakeBoldText = true
        canvas.drawText(DemoData.CLOCK, side, mid + 5 * d, paint)
        val right = canvas.width - 24 * d
        canvas.drawRoundRect(RectF(right - 8 * d, mid - 6 * d, right, mid + 6 * d), 1.5f * d, 1.5f * d, paint)
        canvas.drawRect(right - 5.5f * d, mid - 7.5f * d, right - 2.5f * d, mid - 6 * d, paint)
        canvas.drawPath(Path().apply {
            moveTo(right - 14 * d, mid - 6 * d); lineTo(right - 14 * d, mid + 6 * d); lineTo(right - 26 * d, mid + 6 * d); close()
        }, paint)
        val y = canvas.height - config.bottom * d / 2
        if (config.bottom > 30) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * d
            val step = canvas.width / 4f
            canvas.drawPath(Path().apply { moveTo(step + 5 * d, y - 7 * d); lineTo(step - 6 * d, y); lineTo(step + 5 * d, y + 7 * d); close() }, paint)
            canvas.drawCircle(step * 2, y, 7 * d, paint)
            canvas.drawRect(step * 3 - 6 * d, y - 6 * d, step * 3 + 6 * d, y + 6 * d, paint)
        } else {
            canvas.drawRoundRect(RectF(canvas.width / 2f - 54 * d, y - 2 * d, canvas.width / 2f + 54 * d, y + 2 * d), 2 * d, 2 * d, paint)
        }
    }

    companion object {
        /** When the picture is taken: one-shot animations are over and the radar sweep is a quarter into its turn. */
        const val SETTLE_MS = 4_000L
        const val STEP_MS = 100L
        private const val SCROLL_MS = 1_000L
        private const val MAX_PAGES = 60
        private const val MAP_TRIES = 200
        private val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        private const val STEPS_WITH_WORK = 6
        private const val WORK_TRIES = 10_000
        private val BUSY = Regex("""(CPU|blocking|queue size) = [1-9]|queues = \[[^]]""")
        /** The thread pool behind Dispatchers.IO and Default. */
        private val workers: Any by lazy {
            generateSequence<Class<*>>(Dispatchers.Default.javaClass) { it.superclass }
                .firstNotNullOf { type -> type.declaredFields.firstOrNull { it.name == "coroutineScheduler" } }
                .apply { isAccessible = true }.get(Dispatchers.Default)!!
        }
        private const val REAL_PAUSE_MS = 10L
    }
}

/** Presses a button through its action, so it works even where a large font has pushed the button off the screen. */
fun SemanticsNodeInteraction.press() = performSemanticsAction(SemanticsActions.OnClick)
