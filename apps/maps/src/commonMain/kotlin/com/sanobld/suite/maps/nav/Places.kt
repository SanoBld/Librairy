package com.sanobld.suite.maps.nav

import com.sanobld.suite.core.AppJson
import com.sanobld.suite.maps.data.Poi

fun writePoi(p: Poi): String = AppJson.encodeToString(Poi.serializer(), p)

fun readPoi(text: String): Poi? = runCatching { AppJson.decodeFromString(Poi.serializer(), text) }.getOrNull()
