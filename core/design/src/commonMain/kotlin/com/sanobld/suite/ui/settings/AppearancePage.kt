package com.sanobld.suite.ui.settings

import androidx.compose.animation.animateColorAsState
import com.sanobld.suite.ui.theme.m3Clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState as collectFlowAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.Grain
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.rememberFilePicker
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.core.L
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.CustomFontStore
import com.sanobld.suite.data.NothingFontStore
import com.sanobld.suite.data.NothingSerifStore
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.NothingFigures
import androidx.compose.material.icons.rounded.Newspaper
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.theme.FontCatalog
import com.sanobld.suite.ui.theme.accentFromString
import com.sanobld.suite.ui.theme.buildAppScheme
import com.sanobld.suite.ui.theme.colorToHex
import kotlin.math.roundToInt

// Original app styles + Metrolist palette styles (same ones merged: Tonal spot = Classic,
// Vibrant = Vivid, Neutral = Soft)
private val HarmonyKeys = com.sanobld.suite.ui.theme.ColorHarmonyKeys

private fun onColor(c: Color): Color = if (c.luminance() < 0.5f) Color.White else Color.Black

/** Text, icon, theme, colours and everything else about how the app looks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearancePage(nav: NavController) {
    val settings = SuiteContainer.instance.settings
    val scheme = MaterialTheme.colorScheme
    val text = MaterialTheme.typography

    val theme by settings.collectAsState(Prefs.theme)
    val oled by settings.collectAsState(Prefs.oledMode)
    val harmony by settings.collectAsState(Prefs.colorHarmony)
    val accent by settings.collectAsState(Prefs.accent)
    val accentDarkKey by settings.collectAsState(Prefs.accentDark)
    val useDayNight by settings.collectAsState(Prefs.useDayNightAccent)
    val useHours by settings.collectAsState(Prefs.dayNightUseHours)
    val dayStart by settings.collectAsState(Prefs.dayStartHour)
    val nightStart by settings.collectAsState(Prefs.nightStartHour)
    val useDynamic by settings.collectAsState(Prefs.useDynamicColor)
    val textScale by settings.collectAsState(Prefs.textScale)
    val dotsBefore by settings.collectAsState(Prefs.nothingDots)
    val figuresKey by settings.collectAsState(Prefs.nothingFigures)
    val figures = NothingFigures.of(figuresKey, dotsBefore)
    val serifTitles by settings.collectAsState(Prefs.nothingSerifTitles)
    val nothingFamilies = LocalNothingFonts.current
    val nothingRed by settings.collectAsState(Prefs.nothingRed)
    val appFont by settings.collectAsState(Prefs.appFont)

    val customName by CustomFontStore.name.collectFlowAsState()
    val customFamily by CustomFontStore.family.collectFlowAsState()

    var scaleDraft by remember { mutableFloatStateOf(textScale.toFloat().coerceIn(0.8f, 1.5f)) }
    val pickFont = rememberFilePicker { name, bytes ->
        val err = CustomFontStore.import(settings, bytes, name)
        if (err == null) settings.put(Prefs.appFont, CustomFontStore.FAMILY) else M3Overlay.toast(tx("font_bad"))
    }
    val nothingFont by NothingFontStore.name.collectFlowAsState()
    val pickDotFont = rememberFilePicker { name, bytes ->
        if (NothingFontStore.import(settings, bytes, name) != null) M3Overlay.toast(tx("font_bad"))
    }
    val serifFont by NothingSerifStore.name.collectFlowAsState()
    val pickSerifFont = rememberFilePicker { name, bytes ->
        if (NothingSerifStore.import(settings, bytes, name) != null) M3Overlay.toast(tx("font_bad"))
    }
    var dialog by remember { mutableStateOf<String?>(null) }

    val accentColor = accentFromString(accent)
    val darkAccentColor = accentFromString(accentDarkKey.ifEmpty { accent })
    val autoAccent = useDynamic
    val isCustomAccent = accent.startsWith("#") || SettingsAccentOptions.none { it.key == accent }
    val isDarkNow = scheme.surface.luminance() < 0.5f

    val app = SuiteContainer.instance.app
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing

    SettingsPageFrame(nav, L.settingsAppearance) {
        if (app.styles.size > 1) DesignStyleSection()

        // ── Text ─────────────────────────────────────────────────────────────
        SettingsSection(tx("txt_sec")) {
            row {
                SettingSliderRow(
                    icon = Icons.Rounded.FormatSize,
                    title = tx("txt_size"),
                    valueLabel = "${(scaleDraft * 100).roundToInt()} %",
                    value = scaleDraft,
                    min = 0.8f,
                    max = 1.5f,
                    divisions = 14,
                    onChanged = { scaleDraft = it },
                    onChangeEnd = { settings.put(Prefs.textScale, it.toDouble()) },
                )
            }
            // Nothing has its own fonts
            if (!nothing) row {
                val options = FontCatalog.options.map { o ->
                    ChoiceOption(o.key, if (o.key.isEmpty()) tx("txt_font_def") else o.label)
                } + if (customName.isNotEmpty()) listOf(ChoiceOption(CustomFontStore.FAMILY, customName)) else emptyList()
                SettingChoiceRow(
                    icon = Icons.Rounded.FontDownload,
                    title = tx("txt_font"),
                    options = options,
                    value = appFont,
                    onChanged = { settings.put(Prefs.appFont, it) },
                    fontFamilyFor = { key -> FontCatalog.familyFor(key, customFamily) },
                )
            }
            if (!nothing) row {
                SettingTile(
                    title = tx("font_import"),
                    icon = Icons.Rounded.UploadFile,
                    subtitle = tx("font_import_s"),
                    onClick = {
                        pickFont()
                    },
                )
            }
            if (customName.isNotEmpty() && !nothing) {
                row {
                    SettingTile(
                        title = tx("font_remove"),
                        icon = Icons.Rounded.DeleteOutline,
                        onClick = { CustomFontStore.remove(settings) },
                    )
                }
            }
        }

        // ── Theme ────────────────────────────────────────────────────────────
        SettingsSection(L.settingsTheme) {
            row {
                SettingChoiceRow(
                    icon = Icons.Rounded.Contrast,
                    title = L.settingsTheme,
                    options = listOf(
                        ChoiceOption("system", L.settingsThemeAuto),
                        ChoiceOption("light", L.settingsThemeLight),
                        ChoiceOption("dark", L.settingsThemeDark),
                    ),
                    value = SettingsLogic.themeKey(theme),
                    onChanged = { settings.put(Prefs.theme, it) },
                )
            }
            // Nothing is already pure black in the dark
            if (!nothing) row {
                SettingSwitchRow(
                    Icons.Rounded.PhoneAndroid, L.apOledTitle, oled,
                    if (theme == "light") null else ({ v -> settings.put(Prefs.oledMode, v) }),
                    modifier = Modifier.alpha(if (theme == "light") 0.4f else 1f),
                    subtitle = L.apOledPureBlack,
                )
            }
        }

        if (nothing) {
            SettingsSection(tx("style_nothing")) {
                row {
                    SettingChoiceRow(
                        icon = Icons.Rounded.Grain,
                        title = tx("nothing_figures_t"),
                        options = listOf(
                            ChoiceOption(NothingFigures.Dots.key, tx("nothing_figures_dots")),
                            ChoiceOption(NothingFigures.Serif.key, tx("nothing_figures_serif")),
                            ChoiceOption(NothingFigures.Plain.key, tx("nothing_figures_plain")),
                        ),
                        value = figures.key,
                        onChanged = { settings.put(Prefs.nothingFigures, it) },
                        fontFamilyFor = { key ->
                            when (key) {
                                NothingFigures.Dots.key -> nothingFamilies.dots
                                NothingFigures.Serif.key -> nothingFamilies.serif
                                else -> nothingFamilies.text
                            }
                        },
                    )
                }
                row {
                    SettingSwitchRow(
                        Icons.Rounded.Newspaper, tx("nothing_serif_t"), serifTitles,
                        { v -> settings.put(Prefs.nothingSerifTitles, v) },
                        subtitle = tx("nothing_serif_s"),
                    )
                }
                if (figures == NothingFigures.Dots) row {
                    SettingTile(
                        title = tx("nothing_font_t"),
                        icon = Icons.Rounded.UploadFile,
                        subtitle = nothingFont.ifEmpty { tx("nothing_font_s") },
                        onClick = pickDotFont,
                    )
                }
                if (figures == NothingFigures.Dots && nothingFont.isNotEmpty()) row {
                    SettingTile(
                        title = tx("font_remove"),
                        icon = Icons.Rounded.DeleteOutline,
                        onClick = { NothingFontStore.remove(settings) },
                    )
                }
                if (serifTitles || figures == NothingFigures.Serif) row {
                    SettingTile(
                        title = tx("nothing_serif_font_t"),
                        icon = Icons.Rounded.UploadFile,
                        subtitle = serifFont.ifEmpty { tx("nothing_font_s") },
                        onClick = pickSerifFont,
                    )
                }
                if ((serifTitles || figures == NothingFigures.Serif) && serifFont.isNotEmpty()) row {
                    SettingTile(
                        title = tx("font_remove"),
                        icon = Icons.Rounded.DeleteOutline,
                        onClick = { NothingSerifStore.remove(settings) },
                    )
                }
                if (PlatformCaps.dynamicColor) row {
                    SettingSwitchRow(
                        Icons.Rounded.Palette, tx("nothing_red_t"), nothingRed,
                        { v -> settings.put(Prefs.nothingRed, v) },
                        subtitle = tx("nothing_red_s"),
                    )
                }
            }
        }

        // The colours below belong to Material You
        if (!nothing) SettingsSection(tx("ap_harmony_title")) {
            row {
                // One row; the styles open in a bubble menu with a little bounce (Metrolist style),
                // each with a preview of its colours
                var open by remember { mutableStateOf(false) }
                Box {
                    val cur = buildAppScheme(accentColor, isDarkNow, harmony)
                    SettingTile(
                        title = tx("ap_harmony_title"),
                        subtitle = tx("ap_harmony_${harmony}_sub"),
                        leading = { PaletteDots(cur) },
                        trailing = {
                            // The menu opens right under this pill
                            Box {
                                Text(
                                    tx("ap_harmony_$harmony"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSecondaryContainer,
                                    modifier = Modifier.clip(RoundedCornerShape(50)).background(scheme.secondaryContainer)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                                com.sanobld.suite.ui.components.M3BubbleMenu(
                                    expanded = open,
                                    onDismiss = { open = false },
                                    options = HarmonyKeys,
                                    selected = harmony,
                                    onSelect = { settings.put(Prefs.colorHarmony, it) },
                                    label = { tx("ap_harmony_$it") },
                                    icon = { key -> PaletteDots(buildAppScheme(accentColor, isDarkNow, key)) },
                                )
                            }
                        },
                        onClick = { open = true },
                    )
                }
            }
        }

        // ── Accent colour ────────────────────────────────────────────────────
        if (!nothing) SettingsSection(L.settingsAccentColor) {
            row {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(L.settingsAccentColor, style = text.bodyMedium, fontWeight = FontWeight.SemiBold)
                        if (autoAccent) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                L.settingsAccentAuto,
                                style = text.labelSmall,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(scheme.surfaceContainerHighest)
                                    .border(1.dp, scheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        modifier = Modifier.alpha(if (autoAccent) 0.35f else 1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (opt in SettingsAccentOptions) {
                            val sel = accent == opt.key
                            val ringColor by animateColorAsState(if (sel) scheme.onSurface else Color.Transparent, label = "accRing")
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .then(if (sel) Modifier.shadow(6.dp, CircleShape, spotColor = opt.color) else Modifier)
                                    .clip(CircleShape)
                                    .background(opt.color)
                                    .border(2.5.dp, ringColor, CircleShape)
                                    .m3Clickable(onClick = { settings.put(Prefs.accent, opt.key) }, enabled = !autoAccent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (sel) Icon(Icons.Rounded.Check, tx(opt.labelKey), tint = onColor(opt.color), modifier = Modifier.size(18.dp))
                            }
                        }
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (isCustomAccent) accentColor else Color.Transparent)
                                .border(
                                    if (isCustomAccent) 2.5.dp else 1.5.dp,
                                    if (isCustomAccent) scheme.onSurface else scheme.outlineVariant,
                                    CircleShape,
                                )
                                .m3Clickable(onClick = { dialog = "accent" }, enabled = !autoAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Colorize, L.apCustomColorTooltip,
                                tint = if (isCustomAccent) onColor(accentColor) else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (isCustomAccent && !autoAccent) {
                        Spacer(Modifier.height(10.dp))
                        HexRow(accentColor, 18.dp) { dialog = "accent" }
                    }
                }
            }
        }

        if (!nothing) SettingsSection(L.settingsDayNightAccent) {
            val a = if (autoAccent) 0.3f else 1f
            row {
                SettingSwitchRow(
                    Icons.Rounded.Brightness4, L.settingsDayNightAccentToggle, useDayNight,
                    if (autoAccent) null else ({ v -> settings.put(Prefs.useDayNightAccent, v) }),
                    modifier = Modifier.alpha(a),
                    subtitle = L.settingsDayNightAccentToggleSub,
                )
            }
            if (useDayNight) {
                row {
                    Column(Modifier.fillMaxWidth().alpha(a).padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.DarkMode, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(L.settingsDayNightAccentDark, style = text.bodyMedium, modifier = Modifier.weight(1f))
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .m3Clickable(onClick = { dialog = "dark" }, enabled = !autoAccent)
                                    .clip(CircleShape)
                                    .background(darkAccentColor)
                                    .border(1.dp, scheme.outlineVariant, CircleShape),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            colorToHex(darkAccentColor),
                            style = text.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 32.dp),
                        )
                    }
                }
                row {
                    SettingSwitchRow(
                        Icons.Rounded.Schedule, L.settingsDayNightUseHours, useHours,
                        if (autoAccent) null else ({ v -> settings.put(Prefs.dayNightUseHours, v) }),
                        modifier = Modifier.alpha(a),
                        subtitle = L.settingsDayNightUseHoursSub,
                    )
                }
                if (useHours) {
                    row {
                        SettingTile(
                            title = L.settingsDayNightDayStart,
                            icon = Icons.Rounded.WbSunny,
                            modifier = Modifier.alpha(a),
                            trailing = { TextButton(onClick = { if (!autoAccent) dialog = "dayStart" }) { Text(hourLabel(dayStart)) } },
                            onClick = if (autoAccent) null else ({ dialog = "dayStart" }),
                        )
                    }
                    row {
                        SettingTile(
                            title = L.settingsDayNightNightStart,
                            icon = Icons.Rounded.NightlightRound,
                            modifier = Modifier.alpha(a),
                            trailing = { TextButton(onClick = { if (!autoAccent) dialog = "nightStart" }) { Text(hourLabel(nightStart)) } },
                            onClick = if (autoAccent) null else ({ dialog = "nightStart" }),
                        )
                    }
                }
            }
        }

        if (!nothing && PlatformCaps.dynamicColor) SettingsSection(L.settingsDynamicColor) {
            row {
                SettingSwitchRow(
                    Icons.Rounded.Colorize, L.settingsMaterialYou, useDynamic,
                    { v -> settings.put(Prefs.useDynamicColor, v) },
                    subtitle = if (PlatformCaps.name == "desktop") tx("my_desktop_s") else L.settingsMaterialYouSub,
                )
            }
        }

        AppearanceInterfaceSections()
    }

    when (dialog) {
        "accent" -> ColorPickerDialog(
            initial = accentColor,
            onApply = { settings.put(Prefs.accent, colorToHex(it)); dialog = null },
            onDismiss = { dialog = null },
        )
        "dark" -> ColorPickerDialog(
            initial = darkAccentColor,
            onApply = { settings.put(Prefs.accentDark, colorToHex(it)); dialog = null },
            onDismiss = { dialog = null },
        )
        "dayStart" -> TimeDialog(dayStart, 0, { dialog = null }) { h, _ ->
            settings.put(Prefs.dayStartHour, h)
            dialog = null
        }
        "nightStart" -> TimeDialog(nightStart, 0, { dialog = null }) { h, _ ->
            settings.put(Prefs.nightStartHour, h)
            dialog = null
        }
    }
}

private fun hourLabel(h: Int): String = "${h.toString().padStart(2, '0')}:00"

@Composable
private fun HexRow(color: Color, dot: androidx.compose.ui.unit.Dp, onEdit: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(dot).clip(CircleShape).background(color).border(1.dp, scheme.outlineVariant, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
            colorToHex(color),
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = onEdit) { Text(L.settingsCustomColorEdit) }
    }
}

/** Three dots of a palette (primary, tertiary, secondary container), like a wallpaper style preview. */
@Composable
private fun PaletteDots(p: androidx.compose.material3.ColorScheme) {
    val ring = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (c in listOf(p.primary, p.tertiary, p.secondaryContainer)) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(c).border(0.75.dp, ring, CircleShape))
        }
    }
}
