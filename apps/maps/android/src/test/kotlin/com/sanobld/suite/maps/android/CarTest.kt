package com.sanobld.suite.maps.android

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.media.ImageReader
import android.net.Uri
import android.os.Looper
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.SearchTemplate
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.testing.SessionController
import androidx.car.app.testing.TestAppManager
import androidx.car.app.testing.TestCarContext
import androidx.car.app.testing.TestScreenManager
import androidx.car.app.testing.navigation.TestNavigationManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import com.sanobld.suite.AndroidPlatform
import com.sanobld.suite.SuiteBootstrap
import com.sanobld.suite.core.StringTable
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.SettingsStore
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.MapsApp
import com.sanobld.suite.maps.Positioner
import com.sanobld.suite.maps.android.car.AroundScreen
import com.sanobld.suite.maps.android.car.MapScreen
import com.sanobld.suite.maps.android.car.MapsSession
import com.sanobld.suite.maps.android.car.NearbyScreen
import com.sanobld.suite.maps.android.car.PlacesScreen
import com.sanobld.suite.maps.android.car.RoutesScreen
import com.sanobld.suite.maps.android.car.SearchScreen
import com.sanobld.suite.maps.data.Backend
import com.sanobld.suite.maps.data.LatLon
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Route
import com.sanobld.suite.maps.data.RouteRequest
import com.sanobld.suite.maps.data.SpeedSpan
import com.sanobld.suite.maps.data.Step
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.data.Turn
import com.sanobld.suite.maps.nav.Fix
import com.sanobld.suite.maps.nav.Navigator
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.nav.writePoi
import com.sanobld.suite.maps.data.MapsPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

private val start = Poi("Place des Terreaux", "69001 Lyon", LatLon(45.7640, 4.8357))
private val goal = Poi("Part-Dieu", "69003 Lyon", LatLon(45.7600, 4.8500))
private val route = Route(
    listOf(start.point, LatLon(45.7640, 4.8420), LatLon(45.7600, 4.8420), goal.point),
    listOf(
        Step(Turn.Depart, "Partez vers l'est.", "Rue A", 0),
        Step(Turn.Right, "Tournez à droite dans Rue B.", "Rue B", 1),
        Step(Turn.Roundabout, "Prenez le rond-point, 2e sortie.", "Rue C", 2, exit = 2),
        Step(Turn.Arrive, "Vous êtes arrivé.", "", 3),
    ),
    1600.0, 300.0, tolls = true, speeds = listOf(SpeedSpan(0, 3, 50)),
)

private class Cars : Backend {
    override suspend fun search(query: String, near: LatLon?, language: String) = listOf(goal)
    override suspend fun reverse(point: LatLon) = goal
    override suspend fun nearby(kind: PlaceKind, around: LatLon, fuel: com.sanobld.suite.maps.data.Fuel) = listOf(goal)
    override suspend fun routes(request: RouteRequest) = listOf(route)
    override suspend fun speeds(route: Route, travel: Travel) = emptyList<SpeedSpan>()
    override suspend fun tileTemplate() = ""
    override suspend fun tile(url: String): ByteArray? = null
}

private class Gps : Positioner {
    var listener: ((Fix) -> Unit)? = null
    override fun allowed() = true
    override fun start(precise: Boolean, onFix: (Fix) -> Unit) { listener = onFix }
    override fun stop() { listener = null }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CarTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val gps = Gps()
    private lateinit var navigator: Navigator

    private fun idle(ms: Long = 200) {
        repeat(3) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
            Thread.sleep(50)
        }
    }

    @Before
    fun setUp() {
        AndroidPlatform.app = context as Application
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val file = File.createTempFile("car", "").apply { delete() }.resolveSibling("car${System.nanoTime()}.preferences_pb")
        val settings = runBlocking { SettingsStore.create(PreferenceDataStoreFactory.createWithPath(scope = scope) { file.toOkioPath() }, scope) }
        settings.put(Prefs.locale, "fr")
        settings.put(MapsPrefs.home, writePoi(start))
        SuiteBootstrap.start(MapsApp, settings, scope)
        val until = System.currentTimeMillis() + 5_000
        while (StringTable.getOrNull("tx_maps_start") == null && System.currentTimeMillis() < until) Thread.sleep(20)
        navigator = Navigator(settings, Cars(), gps, null, CoroutineScope(SupervisorJob() + Dispatchers.Main), folder = null)
        Maps.install(navigator)
    }

    /** Every screen of the car is built: the library refuses at that moment what Android Auto would refuse. */
    @Test
    fun aTripOnTheScreenOfTheCar() {
        val car = TestCarContext.createCarContext(context)
        val session = MapsSession()
        SessionController(session, car, Intent()).moveToState(Lifecycle.State.RESUMED)
        idle()
        val screens = car.getCarService(TestScreenManager::class.java)
        val manager = car.getCarService(NavigationManager::class.java) as TestNavigationManager
        val map = screens.screensPushed.filterIsInstance<MapScreen>().single()

        // The surface of the car: what is drawn on it is kept as a picture
        val reader = ImageReader.newInstance(800, 480, PixelFormat.RGBA_8888, 3)
        var last: Bitmap? = null
        // Each picture is taken as it comes: a full queue would block the drawing
        reader.setOnImageAvailableListener({ r -> r.acquireNextImage()?.use { last = bitmap(it) } }, android.os.Handler(Looper.getMainLooper()))
        val surface = (car.getCarService(androidx.car.app.AppManager::class.java) as TestAppManager).surfaceCallback
        assertNotNull(surface)
        surface!!.onSurfaceAvailable(SurfaceContainer(reader.surface, 800, 480, 160))

        gps.listener!!(Fix(start.point, speed = 10.0, accuracy = 5f))
        idle()
        assertTrue(map.onGetTemplate() is NavigationTemplate)

        SearchScreen(car, "part").let { screen ->
            idle(400)
            val template = screen.onGetTemplate() as SearchTemplate
            assertEquals(1, template.itemList!!.items.size)
        }
        assertTrue((PlacesScreen(car).onGetTemplate() as ListTemplate).singleList!!.items.size >= 2)
        assertEquals(6, (NearbyScreen(car).onGetTemplate() as ListTemplate).singleList!!.items.size)
        AroundScreen(car, PlaceKind.Fuel).let { screen ->
            idle()
            assertEquals(1, (screen.onGetTemplate() as ListTemplate).singleList!!.items.size)
        }

        navigator.plan(goal)
        idle()
        assertEquals(1, (RoutesScreen(car).onGetTemplate() as ListTemplate).singleList!!.items.size)

        navigator.start()
        idle()
        gps.listener!!(Fix(LatLon(45.7640, 4.8390), speed = 10.0, accuracy = 5f))
        idle()
        assertEquals(1, manager.navigationStartedCount)
        assertTrue(manager.tripsSent.isNotEmpty())
        val driving = map.onGetTemplate() as NavigationTemplate
        assertTrue(driving.navigationInfo is RoutingInfo)
        assertNotNull(driving.destinationTravelEstimate)
        // The roundabout, with its exit
        gps.listener!!(Fix(LatLon(45.7620, 4.8420), speed = 10.0, accuracy = 5f))
        idle()
        map.onGetTemplate()
        picture(last, "car-driving")

        // The car stops the guidance (another app takes over)
        manager.navigationManagerCallback!!.onStopNavigation()
        idle()
        assertEquals(Trip.None, navigator.trip.value)

        // Google's test drive
        manager.navigationManagerCallback!!.onAutoDriveEnabled()
        navigator.plan(goal, from = start)
        idle()
        navigator.start()
        idle(1500)
        assertTrue((navigator.trip.value as Trip.Driving).simulated)
        navigator.stop()
        idle()
    }

    @Test
    fun aGeoLinkOpensTheRoutes() {
        val car = TestCarContext.createCarContext(context)
        val session = MapsSession()
        SessionController(session, car, Intent("androidx.car.app.action.NAVIGATE", Uri.parse("geo:45.76,4.85"))).moveToState(Lifecycle.State.CREATED)
        idle()
        assertTrue(car.getCarService(TestScreenManager::class.java).screensPushed.any { it is RoutesScreen })
        assertTrue(navigator.trip.value is Trip.Planning)
    }

    @Test
    fun theNotificationGuidesAndGoes() {
        gps.listener = null
        navigator.listen()
        gps.listener!!(Fix(start.point))
        navigator.plan(goal)
        idle()
        navigator.start()
        idle()
        val service = Robolectric.buildService(NavigationService::class.java).create().startCommand(0, 1)
        idle()
        val manager = context.getSystemService(NotificationManager::class.java)
        val shown = shadowOf(manager).allNotifications.single()
        val title = shown.extras.getCharSequence("android.title").toString()
        assertTrue(title, "Tournez à droite" in title)
        navigator.stop()
        idle()
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test
    fun declaresWhatAndroidAutoNeeds() {
        val info = context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.GET_PERMISSIONS or android.content.pm.PackageManager.GET_SERVICES)
        for (p in listOf("androidx.car.app.NAVIGATION_TEMPLATES", "androidx.car.app.ACCESS_SURFACE", "android.permission.FOREGROUND_SERVICE_LOCATION")) {
            assertTrue(p, p in info.requestedPermissions.orEmpty())
        }
        val car = Intent("androidx.car.app.CarAppService").addCategory("androidx.car.app.category.NAVIGATION").setPackage(context.packageName)
        assertEquals(1, context.packageManager.queryIntentServices(car, 0).size)
    }

    private fun bitmap(image: android.media.Image): Bitmap {
        val plane = image.planes[0]
        val bitmap = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(plane.buffer)
        return bitmap
    }

    private fun picture(bitmap: Bitmap?, name: String) {
        val folder = System.getProperty("suite.shots") ?: return
        assertNotNull("nothing was drawn on the car", bitmap)
        val file = File(folder, "maps/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
