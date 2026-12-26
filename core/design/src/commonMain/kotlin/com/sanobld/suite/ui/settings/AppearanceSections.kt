package com.sanobld.suite.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallToAction
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.LensBlur
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.update.shownTabs
import com.sanobld.suite.core.L
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.rememberPlatformHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalIsDarkTheme
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.NothingStyle
import com.sanobld.suite.ui.theme.accentFromString
import com.sanobld.suite.ui.theme.buildAppScheme
import com.sanobld.suite.ui.theme.m3Clickable
import com.sanobld.suite.ui.theme.rememberExpressiveFonts

/** Navigation bar, layout on large screens, vibration and motion blur. */
@Composable
internal fun AppearanceInterfaceSections() {
    val settings = SuiteContainer.instance.settings
    val buzz = rememberPlatformHaptics()

    val labels by settings.collectAsState(Prefs.navLabels)
    val savedStyle by settings.collectAsState(Prefs.navStyle)
    val style = com.sanobld.suite.ui.navigation.NavStyle.resolve(savedStyle)
    val layout by settings.collectAsState(Prefs.navLayout)
    val haptic by settings.collectAsState(Prefs.hapticFeedback)
    val blur by settings.collectAsState(Prefs.motionBlur)

    val manyTabs = SuiteContainer.instance.app.shownTabs.size > 1
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing

    // An app with one screen has no bar
    if (manyTabs) SettingsSection(L.apNavBarSection) {
        row {
            SettingSwitchRow(
                Icons.Rounded.Label, L.apShowTabLabels, labels,
                { settings.put(Prefs.navLabels, it) },
                subtitle = L.apShowTabLabelsSub,
            )
        }
        if (!nothing) row { NavStylePicker(style) { v -> buzz(M3Haptic.Selection); settings.put(Prefs.navStyle, v) } }
    }

    if (manyTabs) SettingsSection(L.pcModeLayout) {
        row {
            SettingChoiceRow(
                icon = Icons.Rounded.DesktopWindows,
                title = L.pcModeNavLayout,
                description = when (layout) {
                    "on" -> L.pcModeHintOn
                    "off" -> L.pcModeHintOff
                    else -> L.pcModeHintAuto
                },
                options = listOf(
                    ChoiceOption("auto", L.pcModeAuto),
                    ChoiceOption("on", L.pcModeSideRail),
                    ChoiceOption("off", L.pcModeBottomBar),
                ),
                value = layout,
                onChanged = { settings.put(Prefs.navLayout, it) },
            )
        }
    }

    SettingsSection(L.apInteractionsSection) {
        row {
            SettingSwitchRow(
                Icons.Rounded.Vibration, L.onboardHapticTitle, haptic,
                { v ->
                    settings.put(Prefs.hapticFeedback, v)
                    // Confirm that it works. The platform buzz ignores the setting, which is not saved yet.
                    if (v) buzz(M3Haptic.Medium)
                },
                subtitle = L.apHapticFeedbackSub,
            )
        }
        // Nothing never blurs
        if (!nothing) row {
            SettingSwitchRow(
                Icons.Rounded.LensBlur, tx("set_mblur_t"), blur,
                { settings.put(Prefs.motionBlur, it) },
                subtitle = tx("set_mblur_s"),
            )
        }
    }
}

/** Material You or Nothing: two cards that show each design. Everything else on the page follows the choice. */
@Composable
internal fun DesignStyleSection() {
    val settings = SuiteContainer.instance.settings
    val buzz = rememberHaptics()
    val current = LocalDesignStyle.current
    val dark = LocalIsDarkTheme.current
    SettingsSection(tx("style_title")) {
        row {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (style in DesignStyle.entries) {
                    if (style !in SuiteContainer.instance.app.styles) continue
                    val nothing = style == DesignStyle.Nothing
                    // Each card is painted in its own colours, also when the other design is on
                    val accent by settings.collectAsState(Prefs.accent)
                    val c = if (nothing) NothingStyle.colors(dark) else buildAppScheme(accentFromString(accent), dark, settings.get(Prefs.colorHarmony))
                    val on = style == current
                    val s = MaterialTheme.colorScheme
                    Column(
                        Modifier.weight(1f)
                            .m3Clickable(
                                onClick = { if (!on) { buzz(M3Haptic.Medium); settings.put(Prefs.designStyle, style.key) } },
                                shape = RoundedCornerShape(24.dp),
                                role = Role.RadioButton,
                            )
                            .semantics { selected = on },
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(24.dp)).background(c.surfaceContainerHigh)
                                .border(if (on) 2.dp else 1.dp, if (on) s.primary else s.outlineVariant, RoundedCornerShape(24.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CompositionLocalProvider(LocalDesignStyle provides style) { if (nothing) {
                                Text("12:30", fontFamily = LocalNothingFonts.current.dots, fontSize = 40.sp, color = c.onSurface, maxLines = 1)
                                Box(Modifier.align(Alignment.TopEnd).padding(16.dp).size(8.dp).clip(CircleShape).background(c.tertiary))
                            } else {
                                com.sanobld.suite.ui.components.M3CookieBadge(color = c.primaryContainer, size = 84.dp) {
                                    Text("12", fontFamily = rememberExpressiveFonts().display, fontSize = 34.sp, fontWeight = FontWeight.Black, color = c.onPrimaryContainer)
                                }
                            } }
                        }
                        Text(
                            if (nothing) tx("style_nothing") else tx("style_material"),
                            style = MaterialTheme.typography.titleMedium, color = if (on) s.primary else s.onSurface,
                            modifier = Modifier.padding(start = 4.dp, top = 10.dp),
                        )
                        Text(
                            if (nothing) tx("style_nothing_s") else tx("style_material_s"),
                            style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Tab bar style: one small drawing per style, in a row that scrolls sideways. */
@Composable
private fun NavStylePicker(value: String, onPick: (String) -> Unit) {
    val s = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CallToAction, null, tint = s.onSurfaceVariant)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(tx("ap_nav_style"), style = MaterialTheme.typography.bodyLarge, color = s.onSurface)
                Text(tx("ap_nav_style_sub"), style = MaterialTheme.typography.bodySmall, color = s.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (id in com.sanobld.suite.ui.navigation.NavStyle.all) {
                val on = id == value
                Column(
                    Modifier.width(96.dp).clip(RoundedCornerShape(18.dp)).m3Clickable(onClick = { onPick(id) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    com.sanobld.suite.ui.navigation.NavStylePreview(id, on, Modifier.fillMaxWidth().height(112.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tx("ap_nav_style_$id"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) s.primary else s.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
