package com.sentinelr8.screenshots

import android.app.Application
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.SystemClock
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.sentinelr8.Edition
import com.sentinelr8.SentinelApp
import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.data.db.SentinelDatabase
import com.sentinelr8.domain.model.ScanCounters
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.service.SentinelServiceController
import com.sentinelr8.ui.hud.NewUserHints
import com.sentinelr8.ui.logs.TripMapSelection
import com.sentinelr8.ui.map.MapTiles
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.config.Configuration
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowBuild

/**
 * Runs one [Render] in a fresh app. `instrumentedPackages` puts the app's own calls to
 * `System.currentTimeMillis()` on Robolectric's clock, which [RenderEnvironment] stops at [DemoData.NOW].
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    // Android 15: the newest that Robolectric runs on Java 17.
    sdk = [35],
    application = RenderApplication::class,
    // Not this package: JUnit wants a test class exactly as it was written.
    instrumentedPackages = [
        "com.sentinelr8.data", "com.sentinelr8.domain", "com.sentinelr8.engine", "com.sentinelr8.service", "com.sentinelr8.ui"
    ],
    shadows = [ShadowMapTiles::class]
)
abstract class RenderTest(private val render: Render) {
    /**
     * The rule's own dispatcher continues a coroutine on whichever thread finished its work, which now and
     * then lost an update. This one queues it for the main thread, as Android does.
     */
    @OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
    @get:Rule val compose = createEmptyComposeRule(StandardTestDispatcher())

    @Before fun setUp() = RenderEnvironment.reset(render.config)
    @After fun tearDown() = RenderEnvironment.close()

    @Test fun render() = Stage(compose, render).use { render.shot.draw(it) }
}

/** Stands in for [SentinelApp], which would start the scanner's background jobs. */
class RenderApplication : Application()

/** The map key belongs to a build, so whether there is one is set per render instead. */
@Implements(MapTiles::class)
class ShadowMapTiles {
    @Implementation fun isConfigured(): Boolean = configured

    companion object {
        @JvmStatic var configured = true
    }
}

/** Everything a screen reaches for outside its parameters, set to the same known state before every render. */
object RenderEnvironment {
    private val zone = TimeZone.getDefault()
    private val locale = Locale.getDefault()
    private val proxies = ProxySelector.getDefault()
    private var database: SentinelDatabase? = null

    val repository: SentinelRepository get() = SentinelApp.repository

    fun reset(config: RenderConfig) {
        TimeZone.setDefault(TimeZone.getTimeZone(DemoData.ZONE))
        Locale.setDefault(Locale.US)
        ProxySelector.setDefault(NoNetwork)
        SystemClock.setCurrentTimeMillis(DemoData.NOW)
        RuntimeEnvironment.setQualifiers(config.qualifiers)
        RuntimeEnvironment.setFontScale(config.fontScale)
        ShadowBuild.setManufacturer("Google")
        // A finger, not a keyboard: otherwise a dialog opens with its first text field focused, which a phone does not do.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

        val app = RuntimeEnvironment.getApplication()
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        shadowOf(app).grantPermissions(*asked.requestedPermissions.orEmpty())
        shadowOf(app.getSystemService(ConnectivityManager::class.java)).setActiveNetworkInfo(null)

        val now = Executor { it.run() }
        val db = Room.inMemoryDatabaseBuilder(app, SentinelDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor(now).setTransactionExecutor(now).build()
        database = db
        setStatic(SentinelDatabase::class.java, "instance", db)
        setStatic(SentinelApp::class.java, "repository", SentinelRepository(app))
        repository.updateSettings { DemoData.settings }

        SentinelServiceController.updateHudState { SentinelHudState() }
        SentinelServiceController.latestR8Hotspots = emptyList()
        SentinelServiceController.updateScanCounters(ScanCounters())
        SentinelServiceController::class.java.getDeclaredField("repository").apply { isAccessible = true }.set(SentinelServiceController, null)
        NewUserHints.load(app)
        TripMapSelection.tripId.value = null
        ShadowMapTiles.configured = true

        Configuration.getInstance().apply {
            userAgentValue = Edition.USER_AGENT
            osmdroidBasePath = app.filesDir
            osmdroidTileCache = DemoTiles.directory
        }
    }

    /** A few days of invented drives: sightings, lockouts, a trip with its trail, what the detector and the crowd said. */
    fun fillLogs() = runBlocking {
        val db = checkNotNull(database)
        repository.logSightings(DemoData.sightings() + DemoData.parkedSightings())
        DemoData.lockouts().forEach { repository.addLockout(it) }
        val trips = DemoData.trips().map { db.tripDao().insertTrip(it) }
        db.tripDao().insertPoints(DemoData.track(trips.first()))
        DemoData.reports().forEach { db.crowdReportDao().upsert(it) }
        if (Edition.HAS_R8_BRIDGE) DemoData.r8Alerts().forEach { db.r8AlertDao().insert(it) }
    }

    fun addCustomRule() { if (Edition.HAS_CUSTOM_RULES) runBlocking { repository.saveCustomSignature(DemoData.customRule) } }

    /** Lets the controller answer from the repository, without the jobs its own `bind` would start. */
    fun connectController() = SentinelServiceController::class.java.getDeclaredField("repository").apply { isAccessible = true }.set(SentinelServiceController, repository)

    fun denyPermissions() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(*app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty())
    }

    /** An empty map cache, as in a build that cannot fetch tiles. */
    fun noTiles() {
        Configuration.getInstance().osmdroidTileCache = File(RuntimeEnvironment.getApplication().filesDir, "no-tiles").apply { mkdirs() }
    }

    /** What the screens that read the app's shared state see. */
    fun use(hud: SentinelHudState) {
        SentinelServiceController.updateHudState { hud }
        repository.updateSettings { hud.settings }
        if (hud.isScanning) SentinelServiceController.updateScanCounters(ScanCounters(blePackets = 4_812, wifiScans = 37))
    }

    fun close() {
        database?.close()
        database = null
        TimeZone.setDefault(zone)
        Locale.setDefault(locale)
        ProxySelector.setDefault(proxies)
    }

    private fun setStatic(owner: Class<*>, field: String, value: Any) =
        owner.getDeclaredField(field).apply { isAccessible = true }.set(null, value)

    /** Second line of defence after "no active network": any request goes to a closed port on this PC. */
    private object NoNetwork : ProxySelector() {
        override fun select(uri: URI?) = listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 9)))
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
    }
}
