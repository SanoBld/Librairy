package com.sanobld.suite.maps.data

/**
 * The kinds of places the map marks and the person can look for around. [classes] are the values of the
 * "class" or "subclass" tags of OpenMapTiles that belong to the kind. [importance] orders the marks when
 * there is no room for all: the smaller, the first shown.
 */
enum class PlaceKind(val key: String, val importance: Int, vararg val classes: String) {
    Airport("airport", 0, "aerodrome", "airport"),
    Train("train", 0, "railway", "station", "subway", "tram_stop", "halt"),
    Hospital("hospital", 1, "hospital"),
    Attraction("attraction", 1, "attraction", "monument", "castle", "viewpoint", "zoo", "theme_park"),
    Museum("museum", 2, "museum", "art_gallery", "gallery"),
    Park("park", 2, "park", "garden"),
    Fuel("fuel", 2, "fuel"),
    Charging("charging", 3, "charging_station"),
    Parking("parking", 3, "parking"),
    Supermarket("supermarket", 2, "grocery", "supermarket", "convenience", "mall", "department_store"),
    Restaurant("restaurant", 3, "restaurant", "food_court"),
    Cafe("cafe", 4, "cafe", "ice_cream"),
    FastFood("fastfood", 4, "fast_food"),
    Bar("bar", 4, "bar", "pub", "beer", "biergarten", "nightclub"),
    Bakery("bakery", 4, "bakery"),
    Pharmacy("pharmacy", 3, "pharmacy"),
    Doctor("doctor", 5, "doctors", "dentist", "clinic", "veterinary"),
    Hotel("hotel", 3, "lodging", "hotel", "hostel", "motel", "guest_house", "campsite"),
    Bank("bank", 5, "bank", "atm", "bureau_de_change"),
    Post("post", 5, "post", "post_office"),
    School("school", 4, "school", "college", "university", "kindergarten"),
    Culture("culture", 3, "cinema", "theatre", "theater", "library", "arts_centre"),
    Sport("sport", 4, "stadium", "sports_centre", "swimming", "swimming_pool", "pitch", "fitness_centre", "golf"),
    Worship("worship", 5, "place_of_worship"),
    Public("public", 4, "town_hall", "townhall", "police", "fire_station", "courthouse"),
    Toilets("toilets", 6, "toilets"),
    Rest("rest", 3, "rest_area", "services"),
    /** Bikes to take in the street. */
    BikeShare("bikeshare", 4, "bicycle_rental"),
    Bus("bus", 6, "bus", "bus_stop", "bus_station"),
    Shop("shop", 6, "shop", "clothing_store", "clothes", "hairdresser", "optician", "florist", "jewelry", "laundry", "car", "bicycle", "books", "toys", "electronics", "furniture", "butcher", "alcohol_shop", "hardware", "florist", "beauty");

    companion object {
        private val byClass = HashMap<String, PlaceKind>().apply { for (k in PlaceKind.entries) for (c in k.classes) getOrPut(c) { k } }

        /** The subclass is the finer of the two tags: a "shop" may be a bakery. */
        fun of(kind: String?, subclass: String?): PlaceKind? =
            // Every statue and mural of a town would hide the shops
            if (subclass == "artwork") null else byClass[subclass] ?: byClass[kind]

        fun byKey(key: String) = entries.firstOrNull { it.key == key }
    }
}
