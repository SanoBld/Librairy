package com.sanobld.suite.core

/** Texts of the common base, in the language of the app. The files are in composeResources/files/strings. */
object L {
    val apCustomColorTooltip: String get() = s("ap_custom_color_tooltip")
    val apHapticFeedbackSub: String get() = s("ap_haptic_feedback_sub")
    val apInteractionsSection: String get() = s("ap_interactions_section")
    val apNavBarSection: String get() = s("ap_nav_bar_section")
    val apOledPureBlack: String get() = s("ap_oled_pure_black")
    val apOledTitle: String get() = s("ap_oled_title")
    val apShowTabLabels: String get() = s("ap_show_tab_labels")
    val apShowTabLabelsSub: String get() = s("ap_show_tab_labels_sub")
    val colorPickerBrightness: String get() = s("color_picker_brightness")
    val colorPickerHue: String get() = s("color_picker_hue")
    val colorPickerInvalid: String get() = s("color_picker_invalid")
    val colorPickerQuickColors: String get() = s("color_picker_quick_colors")
    val colorPickerSaturation: String get() = s("color_picker_saturation")
    val colorPickerTitle: String get() = s("color_picker_title")
    val commonApply: String get() = s("common_apply")
    val commonCancel: String get() = s("common_cancel")
    val commonRetry: String get() = s("common_retry")
    val commonSave: String get() = s("common_save")
    val dashSeparateRow: String get() = s("dash_separate_row")
    val dashSortButton: String get() = s("dash_sort_button")
    val dashSortDone: String get() = s("dash_sort_done")
    val dashSortHint: String get() = s("dash_sort_hint")
    val languageAiNote: String get() = s("language_ai_note")
    val languageChangeNote: String get() = s("language_change_note")
    val navSettings: String get() = s("nav_settings")
    val onboardHapticTitle: String get() = s("onboard_haptic_title")
    val pcModeAuto: String get() = s("pc_mode_auto")
    val pcModeBottomBar: String get() = s("pc_mode_bottom_bar")
    val pcModeHintAuto: String get() = s("pc_mode_hint_auto")
    val pcModeHintOff: String get() = s("pc_mode_hint_off")
    val pcModeHintOn: String get() = s("pc_mode_hint_on")
    val pcModeLayout: String get() = s("pc_mode_layout")
    val pcModeNavLayout: String get() = s("pc_mode_nav_layout")
    val pcModeSideRail: String get() = s("pc_mode_side_rail")
    val settingsAbout: String get() = s("settings_about")
    val settingsAccentAuto: String get() = s("settings_accent_auto")
    val settingsAccentColor: String get() = s("settings_accent_color")
    val settingsAppearance: String get() = s("settings_appearance")
    val settingsCustomColorEdit: String get() = s("settings_custom_color_edit")
    val settingsDayNightAccent: String get() = s("settings_day_night_accent")
    val settingsDayNightAccentDark: String get() = s("settings_day_night_accent_dark")
    val settingsDayNightAccentToggle: String get() = s("settings_day_night_accent_toggle")
    val settingsDayNightAccentToggleSub: String get() = s("settings_day_night_accent_toggle_sub")
    val settingsDayNightDayStart: String get() = s("settings_day_night_day_start")
    val settingsDayNightNightStart: String get() = s("settings_day_night_night_start")
    val settingsDayNightUseHours: String get() = s("settings_day_night_use_hours")
    val settingsDayNightUseHoursSub: String get() = s("settings_day_night_use_hours_sub")
    val settingsDynamicColor: String get() = s("settings_dynamic_color")
    val settingsLanguage: String get() = s("settings_language")
    val settingsMaterialYou: String get() = s("settings_material_you")
    val settingsMaterialYouSub: String get() = s("settings_material_you_sub")
    val settingsTheme: String get() = s("settings_theme")
    val settingsThemeAuto: String get() = s("settings_theme_auto")
    val settingsThemeDark: String get() = s("settings_theme_dark")
    val settingsThemeLight: String get() = s("settings_theme_light")
    val settingsTitle: String get() = s("settings_title")
    val weekdaysShort: List<String> get() = arr("weekdays_short")
}

private fun s(key: String): String = StringTable.get(key)

private fun arr(key: String): List<String> = StringTable.array(key)

private val nonKeyChars = Regex("[^a-z0-9_]")

/**
 * Text for a short key ("lite_t" reads "tx_lite_t"). The apps use it for their own texts too.
 * [args] fill the {name} places. A missing text shows its key, so it is seen at once.
 */
fun tx(key: String, args: Map<String, String>? = null): String {
    var out = StringTable.getOrNull("tx_" + key.lowercase().replace(nonKeyChars, "_")) ?: key
    args?.forEach { (k, v) -> out = out.replace("{$k}", v) }
    return out
}
