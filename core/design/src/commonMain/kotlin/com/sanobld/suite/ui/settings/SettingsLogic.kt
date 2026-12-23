package com.sanobld.suite.ui.settings

/** Plain logic of the settings pages. No screen code here, so it can be tested. */
object SettingsLogic {
    /** "system" | "dark" | "light" for the theme row. Unknown values count as system. */
    fun themeKey(v: String): String = if (v == "dark" || v == "light") v else "system"
}
