package com.sanobld.suite.maps.data

import com.sanobld.suite.data.BoolPref
import com.sanobld.suite.data.ListPref
import com.sanobld.suite.data.StringPref

/** Settings of this app. The common ones are in the base. */
object MapsPrefs {
    val travel = StringPref("maps_travel", "car")
    val avoidTolls = BoolPref("maps_avoid_tolls", false)
    val avoidHighways = BoolPref("maps_avoid_highways", false)
    val avoidFerries = BoolPref("maps_avoid_ferries", false)
    val voice = BoolPref("maps_voice", true)
    val speedLimit = BoolPref("maps_speed_limit", true)
    val units = StringPref("maps_units", "km")        // km | mi
    val mapTheme = StringPref("maps_map_theme", "auto") // auto | light | dark
    val keepScreen = BoolPref("maps_keep_screen", true)
    /** 3d | flat | off */
    val buildings = StringPref("maps_buildings_style", "auto")   // auto | 3d | flat | off
    /** Kinds of things left off the map, keys of MapFilter. */
    val hidden = ListPref("maps_hidden")
    /** Half the frames while guiding, to spare the battery. */
    val saver = BoolPref("maps_saver", false)
    val mode = StringPref("maps_mode", "standard")      // a MapMode
    /** Above the limit: voice | sound | off */
    val speedWarn = StringPref("maps_speed_warn", "voice")
    /** km/h above the limit before the voice speaks. */
    val tolerance = StringPref("maps_tolerance", "5")  // 0 | 5 | 10 | 20
    /** A soft sound before an alert is said. */
    val chime = BoolPref("maps_chime", true)
    /** Only alerts are said, not the turns. */
    val alertsOnly = BoolPref("maps_alerts_only", false)
    val parkingOffer = BoolPref("maps_parking_offer", true)
    /** While guiding: shown over the lock screen, and in a small window when the app is left. */
    /** Distance and time driven are added up, on the device only. */
    val keepStats = BoolPref("maps_keep_stats", true)
    val lockScreen = BoolPref("maps_lock_screen", true)
    /** When the app is left while guiding: window | bubble | off */
    val away = StringPref("maps_away", "window")
    /** The person's own TomTom key, for live traffic. Stays on the device. */
    /** Speed bumps and level crossings on the way. */
    val bumps = BoolPref("maps_bumps", true)
    /** A quieter voice and sound. */
    val softVoice = BoolPref("maps_voice_soft", false)
    /** Only what is needed to find the way, as Waze does when asked. */
    val briefVoice = BoolPref("maps_voice_brief", false)
    /** The shape of the position: arrow | chevron | dot | car */
    /** The chip of the next road: off | none (the name alone) | distance | arrow */
    val signExtra = StringPref("maps_sign_extra", "none")
    val puck = StringPref("maps_puck", "arrow")
    /** Buttons for the music of the phone while guiding. */
    val music = BoolPref("maps_music", false)
    /** Moving without a route: the map follows from behind. */
    val cruise = BoolPref("maps_cruise", true)
    /** Contacts with an address shown on the map. */
    val contacts = BoolPref("maps_contacts", false)
    /** Where each address of a contact is, "address|lat|lon". */
    val contactPlaces = ListPref("maps_contact_places")
    /** Kinds of places kept first on the home panel. */
    val pinned = ListPref("maps_pinned")
    /** The buttons of the home panel, as arranged by hand. */
    val order = ListPref("maps_home_order")
    /** Learn the ways actually taken, to propose them. Off until asked; stays on the device. */
    val learn = BoolPref("maps_learn", false)
    val habits = ListPref("maps_habits")
    val bikeCalm = BoolPref("maps_bike_calm", false)
    val bikeFlat = BoolPref("maps_bike_flat", false)
    val walkNoStairs = BoolPref("maps_walk_no_stairs", false)
    /** A neural voice downloaded on the device, a VoiceModel id; empty for the voice of the phone. */
    val convoyName = StringPref("maps_convoy_name", "")
    val convoyCars = BoolPref("maps_convoy_cars", true)
    val convoyWays = BoolPref("maps_convoy_ways", true)
    val voiceModel = StringPref("maps_voice_model")
    val trafficKey = StringPref("maps_traffic_key")
    val trafficLayer = BoolPref("maps_traffic_layer", true)
    val events = BoolPref("maps_events", true)          // works and accidents on the routes
    val dangers = BoolPref("maps_dangers", true)        // zones de danger on the routes
    val view = StringPref("maps_view", "tilted")        // while guiding: tilted | flat | north
    /** While guiding: "smart" frames each turn, "classic" stays behind the car. */
    val camera = StringPref("maps_camera", "smart")
    val routeColor = StringPref("maps_route_color", "accent")
    val meColor = StringPref("maps_me_color", "accent")
    val tinted = BoolPref("maps_tinted", true)          // the map takes the colours of the phone
    val marks = BoolPref("maps_marks", true)            // shops, stations... on the map
    val fuel = StringPref("maps_fuel", "gazole")        // a Fuel
    /** Where the car was left, a JSON [Poi]. */
    val parked = StringPref("maps_parked")

    /** Home, work and the kept places, each a JSON [Poi]. */
    val home = StringPref("maps_home")
    val work = StringPref("maps_work")
    val favorites = ListPref("maps_favorites")

    /** Off until the person asks: the trips stay on the device either way. */
    val history = BoolPref("maps_history", false)
    val recent = ListPref("maps_recent")

    /** The reminder about driving was read. */
    val reminded = BoolPref("maps_reminded", false)
    /** "lat,lon" of the last position, so that the map opens where the person was. */
    val lastPosition = StringPref("maps_last_position")

    /** Trips saved for later, with their day; off until asked for. */
    val trips = BoolPref("maps_trips", false)
    val plans = ListPref("maps_plans")
    /** Stations, chargers and breaks offered on a long trip; off until asked for. */
    val longStops = BoolPref("maps_long_stops", false)
    val energy = StringPref("maps_energy", "fuel")      // fuel | electric
    /** How far the car goes on a full tank or a full charge, in km; empty for the usual. */
    val range = StringPref("maps_range")
}
