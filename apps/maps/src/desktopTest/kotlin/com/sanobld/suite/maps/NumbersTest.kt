package com.sanobld.suite.maps

import com.sanobld.suite.maps.nav.spokenNumbers
import kotlin.test.Test
import kotlin.test.assertEquals

class NumbersTest {
    @Test
    fun chineseInWords() {
        assertEquals("前方二百米，从第二个出口驶出", spokenNumbers("前方200米，从第2个出口驶出", "zh"))
        assertEquals("一点五公里", spokenNumbers("1.5公里", "zh"))
        assertEquals("一千零五十米", spokenNumbers("1050米", "zh"))
        assertEquals("两公里，十五分钟", spokenNumbers("2公里，15分钟", "zh"))
    }

    @Test
    fun arabicInWords() {
        assertEquals("بعد مئتين متر، اسلك المخرج الثاني", spokenNumbers("بعد 200 متر، اسلك المخرج 2", "ar"))
        assertEquals("خمسة وعشرين دقيقة", spokenNumbers("25 دقيقة", "ar"))
        assertEquals("واحد فاصلة خمسة كيلومتر", spokenNumbers("1,5 كيلومتر", "ar"))
        assertEquals("ألف وخمسمئة", spokenNumbers("1500", "ar"))
    }

    @Test
    fun othersAreLeftAlone() = assertEquals("Dans 200 mètres", spokenNumbers("Dans 200 mètres", "fr"))
}
