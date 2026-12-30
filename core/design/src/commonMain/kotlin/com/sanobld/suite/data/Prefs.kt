package com.sanobld.suite.data

/**
 * Settings every app of the suite has (same options as LastStats, without the music ones).
 * Each app adds its own next to its feature code, with its own key prefix.
 */
object Prefs {
    /** Design of the app: "material" (Material You) or "nothing". See DesignStyle. */
    val designStyle = StringPref("suite_design_style", "material")

    /**
     * Nothing only. Big numbers: "dots", "serif" (the newspaper style) or "plain"; empty follows the older
     * on/off setting. Then the serif for titles, the imported dot font, and the red accent (off: the system colour).
     */
    val nothingFigures = StringPref("suite_nothing_figures", "")
    val nothingSerifTitles = BoolPref("suite_nothing_serif_titles", true)
    val nothingDots = BoolPref("suite_nothing_dots", true)
    val nothingFontB64 = StringPref("suite_nothing_font_b64")
    val nothingFontName = StringPref("suite_nothing_font_name")
    val nothingSerifB64 = StringPref("suite_nothing_serif_b64")
    val nothingSerifName = StringPref("suite_nothing_serif_name")
    val nothingRed = BoolPref("suite_nothing_red", true)

    /** How times are written: "auto" (like the device), "24" or "12". */
    val hourFormat = StringPref("suite_hour_format", "auto")

    val theme = StringPref("suite_theme", "system")    // system | light | dark
    val accent = StringPref("suite_accent", "purple")  // named key or #RRGGBB
    val accentDark = StringPref("suite_accent_dark")
    val useDayNightAccent = BoolPref("suite_use_daynight_accent", false)
    val dayNightUseHours = BoolPref("suite_daynight_use_hours", false)
    val dayStartHour = IntPref("suite_daynight_day_start_hour", 7)
    val nightStartHour = IntPref("suite_daynight_night_start_hour", 20)
    val useDynamicColor = BoolPref("suite_use_dynamic_color", false)
    val oledMode = BoolPref("suite_oled_mode", false)
    val colorHarmony = StringPref("suite_color_harmony", "mono") // a key of ColorHarmonyKeys (ui/theme/Color.kt)
    val locale = StringPref("suite_locale", "fr")
    val textScale = DoublePref("suite_text_scale", 1.0)
    val appFont = StringPref("suite_app_font", "GoogleSansFlex")
    val customFontB64 = StringPref("suite_custom_font_b64")
    val customFontName = StringPref("suite_custom_font_name")
    val navLabels = BoolPref("suite_nav_labels", true)
    /** Tab bar style (NavStyle): classic | floating | docked | pill | minimal. Empty = from navFloating. */
    val navStyle = StringPref("suite_nav_style", "")
    val navLayout = StringPref("suite_pc_mode", "auto")     // auto | on (side rail) | off (bottom bar)
    val railCollapsed = BoolPref("suite_rail_collapsed", false)
    val hapticFeedback = BoolPref("suite_haptic_feedback", true)
    val motionBlur = BoolPref("suite_motion_blur", true)
    val ecoModeManual = BoolPref("suite_eco_mode_manual", false)
    val ecoModeAuto = BoolPref("suite_eco_mode_auto", false)
    val ecoModeThreshold = IntPref("suite_eco_mode_threshold", 20)
    val ecoModeSystem = BoolPref("suite_eco_mode_system", false)
    /** Animations: 0 full, 1 reduced (short fades, no loops or blur), 2 none (everything appears at once). */
    val animLevel = IntPref("suite_anim_level", 0)
    /** Mode for less powerful devices: "auto" (from the hardware), "on" or "off". See LiteMode. */
    val liteMode = StringPref("suite_lite_mode", "auto")

    /** Updates (update/Updater.kt): look by itself, notify while closed, take pre-releases too. */
    val updateAuto = BoolPref("suite_update_auto", true)
    val updateNotify = BoolPref("suite_update_notify", false)
    val updateBeta = BoolPref("suite_update_beta", false)
    val updateLastCheck = LongPref("suite_update_last_check")
    /** Newest version found (empty: up to date), and the last one a notification was sent for. */
    val updateSeen = StringPref("suite_update_seen")
    val updateNotified = StringPref("suite_update_notified")
}
