@file:Suppress("DEPRECATION") // Titles set this way work on every car, the new "Header" only on the recent ones

package com.sanobld.suite.maps.android.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MessageInfo
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.lifecycleScope
import com.sanobld.suite.core.LocaleManager
import com.sanobld.suite.core.tx
import com.sanobld.suite.maps.Maps
import com.sanobld.suite.maps.co2Text
import com.sanobld.suite.maps.data.MapsPrefs
import com.sanobld.suite.maps.data.Fuel
import com.sanobld.suite.maps.data.PlaceKind
import com.sanobld.suite.maps.data.Poi
import com.sanobld.suite.maps.data.Travel
import com.sanobld.suite.maps.distanceText
import com.sanobld.suite.maps.durationText
import com.sanobld.suite.maps.nav.Problem
import com.sanobld.suite.maps.nav.Trip
import com.sanobld.suite.maps.nav.readPoi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun action(icon: ImageVector, onClick: () -> Unit) = Action.Builder().setIcon(carIcon(icon)).setOnClickListener(onClick).build()

/** How many rows the car accepts in a list. */
private fun Screen.limit(): Int = runCatching {
    // Cars of the first level cannot say: six is allowed everywhere
    if (carContext.carAppApiLevel < 2) 6
    else carContext.getCarService(ConstraintManager::class.java).getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
}.getOrDefault(6)

/** The map, with the next turn while guiding. */
class MapScreen(car: CarContext, private val map: CarMap) : Screen(car) {
    private var trip: Trip = Trip.None
    private var shown = ""

    /** The car limits how often its screen is rebuilt: only when something written on it changes. */
    fun update(next: Trip) {
        trip = next
        val key = when (next) {
            is Trip.Driving -> "${next.progress.next?.at}|${distanceText(next.progress.toNext, "km")}|${next.rerouting}|${(next.progress.secondsLeft / 60).toInt()}"
            is Trip.Arrived -> "arrived"
            else -> "map"
        }
        if (key != shown) {
            shown = key
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val navigator = Maps.navigator
        val builder = NavigationTemplate.Builder()
        builder.setMapActionStrip(
            ActionStrip.Builder()
                .addAction(Action.PAN)
                .addAction(action(Icons.Rounded.Add) { map.zoom(2f) })
                .addAction(action(Icons.Rounded.Remove) { map.zoom(0.5f) })
                .addAction(action(Icons.Rounded.MyLocation) { map.recenter() })
                .build(),
        )
        val strip = ActionStrip.Builder()
        when (val t = trip) {
            is Trip.Driving -> {
                val voice = navigator.settings.get(MapsPrefs.voice)
                strip.addAction(
                    action(if (voice) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff) {
                        navigator.settings.put(MapsPrefs.voice, !voice)
                        invalidate()
                    },
                )
                strip.addAction(Action.Builder().setTitle(tx("maps_stop")).setOnClickListener { navigator.stop() }.build())
                val p = t.progress
                val step = p.next
                builder.setNavigationInfo(
                    RoutingInfo.Builder().apply {
                        if (t.rerouting || step == null) setLoading(true)
                        else {
                            setCurrentStep(carStep(step), carDistance(p.toNext))
                            p.after?.let { setNextStep(carStep(it)) }
                        }
                    }.build(),
                )
                builder.setDestinationTravelEstimate(estimate(p.remaining, p.secondsLeft))
            }
            is Trip.Arrived -> {
                strip.addAction(Action.Builder().setTitle(tx("maps_done")).setOnClickListener { navigator.stop() }.build())
                builder.setNavigationInfo(MessageInfo.Builder(tx("maps_arrived")).setText(t.to.name.ifEmpty { tx("maps_pin") }).build())
            }
            else -> {
                strip.addAction(action(Icons.Rounded.Search) { screenManager.push(SearchScreen(carContext)) })
                strip.addAction(action(Icons.Rounded.Star) { screenManager.push(PlacesScreen(carContext)) })
                if (t is Trip.Planning) strip.addAction(Action.Builder().setTitle(tx("maps_cancel")).setOnClickListener { navigator.stop() }.build())
            }
        }
        return builder.setActionStrip(strip.build()).build()
    }
}

/** Public transport is no way to go for someone in a car. */
private fun planFromCar(to: Poi) {
    val navigator = Maps.navigator
    if (navigator.travel == Travel.Transit) navigator.settings.put(MapsPrefs.travel, Travel.Car.key)
    navigator.plan(to)
}

private fun Screen.places(list: List<Poi>, empty: String): ItemList = ItemList.Builder().apply {
    setNoItemsMessage(empty)
    for (p in list.take(limit())) {
        addItem(
            Row.Builder().setTitle(p.name).apply { if (p.detail.isNotEmpty()) addText(p.detail) }.setOnClickListener {
                planFromCar(p)
                screenManager.push(RoutesScreen(carContext))
            }.build(),
        )
    }
}.build()

/** The car gives the keyboard, or listens: typing is blocked by it while driving. */
class SearchScreen(car: CarContext, private val start: String = "") : Screen(car) {
    private var found: List<Poi> = emptyList()
    private var busy = false
    private var job: Job? = null

    init {
        if (start.isNotEmpty()) search(start, wait = false)
    }

    private fun search(text: String, wait: Boolean) {
        job?.cancel()
        if (text.trim().length < 3) return
        job = lifecycleScope.launch {
            if (wait) delay(600)
            busy = true
            invalidate()
            found = try {
                Maps.navigator.backend.search(text.trim(), Maps.navigator.lastKnown(), LocaleManager.code.value)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            busy = false
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val builder = SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) = search(searchText, wait = true)
            override fun onSearchSubmitted(searchText: String) = search(searchText, wait = false)
        }).setHeaderAction(Action.BACK).setSearchHint(tx("maps_search")).setShowKeyboardByDefault(start.isEmpty())
        if (start.isNotEmpty()) builder.setInitialSearchText(start)
        if (busy) builder.setLoading(true) else builder.setItemList(places(found, tx("maps_nothing")))
        return builder.build()
    }
}

/** Home, work, favourites, recent places, then what is around. */
class PlacesScreen(car: CarContext) : Screen(car) {
    override fun onGetTemplate(): Template {
        val s = Maps.navigator.settings
        val kept = (listOf(s.get(MapsPrefs.home), s.get(MapsPrefs.work)) + s.get(MapsPrefs.favorites) + s.get(MapsPrefs.recent))
            .mapNotNull(::readPoi).distinctBy { it.point }
        val list = ItemList.Builder()
        // The first row leads to what is around, the others are places
        list.addItem(Row.Builder().setTitle(tx("maps_around")).setBrowsable(true).setOnClickListener { screenManager.push(NearbyScreen(carContext)) }.build())
        for (p in kept.take(limit() - 1)) {
            list.addItem(
                Row.Builder().setTitle(p.name).apply { if (p.detail.isNotEmpty()) addText(p.detail) }.setOnClickListener {
                    planFromCar(p)
                    screenManager.push(RoutesScreen(carContext))
                }.build(),
            )
        }
        return ListTemplate.Builder().setTitle(tx("maps_app")).setHeaderAction(Action.BACK).setSingleList(list.build()).build()
    }
}

/** What one looks for from a car. */
private val CarKinds = listOf(PlaceKind.Fuel, PlaceKind.Charging, PlaceKind.Parking, PlaceKind.Rest, PlaceKind.Restaurant, PlaceKind.Supermarket)

class NearbyScreen(car: CarContext) : Screen(car) {
    override fun onGetTemplate(): Template {
        val list = ItemList.Builder()
        for (kind in CarKinds.take(limit())) {
            list.addItem(Row.Builder().setTitle(tx("maps_kind_${kind.key}")).setBrowsable(true).setOnClickListener { screenManager.push(AroundScreen(carContext, kind)) }.build())
        }
        return ListTemplate.Builder().setTitle(tx("maps_app")).setHeaderAction(Action.BACK).setSingleList(list.build()).build()
    }
}

class AroundScreen(car: CarContext, private val kind: PlaceKind) : Screen(car) {
    private var found: List<Poi>? = null

    init {
        lifecycleScope.launch {
            found = try {
                Maps.navigator.lastKnown()?.let { Maps.navigator.backend.nearby(kind, it, Fuel.of(Maps.navigator.settings.get(MapsPrefs.fuel))) }
                    .orEmpty().map { p -> p.copy(name = p.name.ifEmpty { tx("maps_kind_${p.kind}") }) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val builder = ListTemplate.Builder().setTitle(tx("maps_kind_${kind.key}")).setHeaderAction(Action.BACK)
        val list = found
        if (list == null) builder.setLoading(true)
        else builder.setSingleList(places(list, tx(if (Maps.navigator.lastKnown() == null) "maps_no_position" else "maps_nothing")))
        return builder.build()
    }
}

/** The routes to the place chosen: one touch starts. */
class RoutesScreen(car: CarContext) : Screen(car) {
    init {
        lifecycleScope.launch { Maps.navigator.trip.collect { invalidate() } }
    }

    override fun onGetTemplate(): Template {
        val trip = Maps.navigator.trip.value as? Trip.Planning
        val builder = ListTemplate.Builder().setHeaderAction(Action.BACK)
            .setTitle(trip?.to?.name?.ifEmpty { null } ?: tx("maps_route"))
        if (trip?.busy == true) return builder.setLoading(true).build()
        val units = Maps.navigator.settings.get(MapsPrefs.units)
        val list = ItemList.Builder()
        list.setNoItemsMessage(tx(when (trip?.problem) { Problem.NoPosition -> "maps_no_position"; Problem.Offline -> "maps_offline"; else -> "maps_no_route" }))
        trip?.routes?.take(limit())?.forEachIndexed { i, r ->
            val notes = listOfNotNull(
                tx("maps_tolls").takeIf { r.tolls },
                tx("maps_highway").takeIf { r.highways },
                co2Text(r.metres / 1000 * Maps.navigator.travel.co2).takeIf { Maps.navigator.travel.co2 > 0 },
            ).joinToString(" · ")
            list.addItem(
                Row.Builder().setTitle(tx("maps_start") + " · " + durationText(r.seconds) + " · " + distanceText(r.metres, units))
                    .apply { if (notes.isNotEmpty()) addText(notes) }
                    .setOnClickListener {
                        Maps.navigator.choose(i)
                        Maps.navigator.start()
                        screenManager.popToRoot()
                    }.build(),
            )
        }
        return builder.setSingleList(list.build()).build()
    }
}
