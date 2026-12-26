package com.sanobld.suite.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.AppConstants
import com.sanobld.suite.core.currentHour
import com.sanobld.suite.data.CustomFontStore
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState
import androidx.compose.runtime.collectAsState as collectFlowAsState
import androidx.compose.foundation.layout.fillMaxSize

/** Theme mode saved in settings: "system", "light" or "dark". */
fun isDarkFor(mode: String, systemDark: Boolean): Boolean = when (mode) {
    "light" -> false
    "dark" -> true
    else -> systemDark
}

/**
 * The colour scheme the person asked for: accent (with day and night variants),
 * system colours, harmony and OLED black.
 */
@Composable
private fun resolveColorScheme(dark: Boolean): ColorScheme {
    val container = SuiteContainer.instance
    val settings = container.settings
    val state = container.state
    val accentKey by settings.collectAsState(Prefs.accent)
    val accentDarkKey by settings.collectAsState(Prefs.accentDark)
    val useDayNight by settings.collectAsState(Prefs.useDayNightAccent)
    val useHours by settings.collectAsState(Prefs.dayNightUseHours)
    val dayStart by settings.collectAsState(Prefs.dayStartHour)
    val nightStart by settings.collectAsState(Prefs.nightStartHour)
    val useDynamic by settings.collectAsState(Prefs.useDynamicColor)
    val oled by settings.collectAsState(Prefs.oledMode)
    val harmony by settings.collectAsState(Prefs.colorHarmony)
    val tick by state.minuteTick.collectFlowAsState()
    val system = if (useDynamic) systemColorScheme(dark) else null

    return remember(
        dark, system, accentKey, accentDarkKey, useDayNight, useHours, dayStart, nightStart,
        useDynamic, oled, harmony, if (useHours) tick else 0,
    ) {
        val accent = accentFromString(accentKey)
        val accentNight = if (accentDarkKey.isNotEmpty()) accentFromString(accentDarkKey) else accentFromString(accentKey)
        val nightNow = useHours && isNightByHour(dayStart, nightStart, currentHour())
        val seed = when {
            !useDayNight -> accent
            useHours -> if (nightNow) accentNight else accent
            else -> if (dark) accentNight else accent
        }
        val base = if (system != null) {
            buildSystemScheme(system, harmony, dark)
        } else {
            buildAppScheme(seed, dark, harmony)
        }
        if (dark && oled) applyOled(base, harmony) else base
    }
}

/** Nothing: black, white and one accent, red or taken from the wallpaper. */
@Composable
private fun nothingColorScheme(dark: Boolean): ColorScheme {
    val red by SuiteContainer.instance.settings.collectAsState(Prefs.nothingRed)
    val system = if (red) null else systemColorScheme(dark)
    return remember(dark, system) {
        if (system == null) NothingStyle.colors(dark) else NothingStyle.colors(dark, system.primary, system.onPrimary)
    }
}

/** Colours change with the motion scheme's effects spring (as in Metrolist). */
@Composable
private fun animatedScheme(target: ColorScheme, spec: androidx.compose.animation.core.FiniteAnimationSpec<Float>): ColorScheme {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        from = lerpScheme(from, to, progress.value)
        to = target
        progress.snapTo(0f)
        progress.animateTo(1f, spec)
    }
    return lerpScheme(from, to, progress.value)
}

/** Theme of every app: the chosen design (Material You or Nothing) with the person's settings. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SuiteTheme(content: @Composable () -> Unit) {
    val container = SuiteContainer.instance
    val settings = container.settings
    val state = container.state

    val styleKey by settings.collectAsState(Prefs.designStyle)
    val style = DesignStyle.of(styleKey).takeIf { it in container.app.styles } ?: container.app.styles.first()
    val nothing = style == DesignStyle.Nothing
    val mode by settings.collectAsState(Prefs.theme)
    val fontKey by settings.collectAsState(Prefs.appFont)
    val textScale by settings.collectAsState(Prefs.textScale)
    val blurSetting by settings.collectAsState(Prefs.motionBlur)
    val eco by state.ecoModeActive.collectFlowAsState()
    val customFamily by CustomFontStore.family.collectFlowAsState()
    val animLevel by settings.collectAsState(Prefs.animLevel)
    val systemAnimsOff by rememberSystemAnimationsDisabled()
    val lite = com.sanobld.suite.core.rememberLiteMode()

    val dark = isDarkFor(mode, isSystemInDarkTheme())
    val motion = if (nothing) NothingStyle.motion else MaterialStyleMotion
    androidx.compose.runtime.SideEffect { M3Motion.bouncy = motion.bouncy }
    val noAnims = animLevel >= 2
    val motionScheme = when {
        noAnims -> InstantMotionScheme
        nothing -> NothingStyle.motionScheme
        else -> remember { androidx.compose.material3.MotionScheme.expressive() }
    }
    val target = if (nothing) nothingColorScheme(dark) else resolveColorScheme(dark)
    // No animations: the colours change at once (no tween of the whole scheme on every change)
    val animated = animatedScheme(target, motionScheme.defaultEffectsSpec())
    val scheme = if (noAnims) target else animated
    val expressiveFonts = rememberExpressiveFonts()
    val nothingFonts = rememberNothingFonts()
    val dotsBefore by settings.collectAsState(Prefs.nothingDots)
    val figuresKey by settings.collectAsState(Prefs.nothingFigures)
    val figures = NothingFigures.of(figuresKey, dotsBefore)
    val serifTitles by settings.collectAsState(Prefs.nothingSerifTitles)
    val typography = remember(nothing, fontKey, customFamily, expressiveFonts, nothingFonts, figures, serifTitles) {
        if (nothing) NothingStyle.typography(nothingFonts, figures, serifTitles)
        else appTypography(
            FontCatalog.familyFor(fontKey, customFamily),
            if (fontKey == FontCatalog.DEFAULT_KEY) expressiveFonts else null,
        )
    }
    // Text drawn on canvases (charts, rings) is measured outside the theme: it reads the app font here
    androidx.compose.runtime.SideEffect { CanvasFont.family = typography.labelMedium.fontFamily }
    val reduced = systemAnimsOff || eco || lite || animLevel >= 1
    val blurOn = !motion.plain && blurSetting && !eco && !lite && animLevel == 0

    // Material 3 Expressive, as Metrolist: expressive motion scheme (springs) for every component.
    androidx.compose.material3.MaterialExpressiveTheme(
        colorScheme = scheme,
        typography = typography,
        shapes = if (nothing) NothingStyle.shapes else AppShapes,
        motionScheme = motionScheme,
    ) {
        // Nothing: no wave, the pressed shape gets a little lighter
        val indication = if (nothing) rememberPressIndication() else androidx.compose.material3.ripple()
        CompositionLocalProvider(
            LocalDesignStyle provides style,
            LocalStyleMotion provides motion,
            LocalNothingFonts provides nothingFonts,
            LocalIsDarkTheme provides dark,
            LocalReducedMotion provides reduced,
            com.sanobld.suite.ui.theme.LocalNoAnimations provides noAnims,
            LocalBlurEnabled provides blurOn,
            LocalIndication provides indication,
        ) {
            AppTextScale(
                scale = textScale.toFloat().coerceIn(AppConstants.TEXT_SCALE_MIN.toFloat(), AppConstants.TEXT_SCALE_MAX.toFloat()),
                dark = dark,
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged {
                            M3Origin.rootWidth = it.width.toFloat()
                            M3Origin.rootHeight = it.height.toFloat()
                        }
                        // Watches (never consumes) every press, so the next page can grow from it.
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    if (e.type == PointerEventType.Press) {
                                        e.changes.firstOrNull()?.let { M3Origin.notePress(it.position.x, it.position.y) }
                                    }
                                }
                            }
                        },
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    content = content,
                )
            }
        }
    }
}

/** Component colours that follow the accent. */
object AppComponentColors {
    /** Calendar dialogs: tonal surface, tinted header, round selected day. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun datePicker(): DatePickerColors {
        val cs = MaterialTheme.colorScheme
        return DatePickerDefaults.colors(
            containerColor = cs.surfaceContainerHigh,
            headlineContentColor = cs.onPrimaryContainer,
            selectedDayContainerColor = cs.primary,
            selectedDayContentColor = cs.onPrimary,
            todayContentColor = cs.primary,
            todayDateBorderColor = cs.primary,
            selectedYearContainerColor = cs.primary,
            selectedYearContentColor = cs.onPrimary,
            dayInSelectionRangeContainerColor = cs.primaryContainer,
            dividerColor = Color.Transparent,
        )
    }
}


/** The app font for text drawn straight on a canvas, where no TextStyle of the theme reaches. */
object CanvasFont {
    var family: androidx.compose.ui.text.font.FontFamily? = null
}
