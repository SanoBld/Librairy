package com.sanobld.suite.ui.settings

import com.sanobld.suite.ui.theme.groupGap
import com.sanobld.suite.update.openUpdatesPage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SettingsBackupRestore
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.core.L
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.PlatformCaps
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.supportedLocaleFor
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.components.segmentedGroupShape
import com.sanobld.suite.ui.navigation.NavController

/** The settings home: the pages of the app first, then the ones every app of the suite has. */
@Composable
fun SettingsPage(nav: NavController) {
    val container = SuiteContainer.instance
    val app = container.app
    val locale by container.settings.collectAsState(Prefs.locale)
    val anim by container.settings.collectAsState(Prefs.animLevel)
    SettingsPageFrame(nav, L.settingsTitle) {
        if (app.settingsPages.isNotEmpty()) {
            SettingsGroup(app.name()) {
                app.settingsPages.forEachIndexed { i, p ->
                    PageRow(p.icon, p.title(), p.subtitle(), i == 0, i == app.settingsPages.lastIndex) {
                        nav.push("settings_app_${p.id}") { p.content(it) }
                    }
                }
            }
        }
        // Updates are a page of the settings, not a button of the bar
        if (!app.updatesAsTab && com.sanobld.suite.update.Updater.supported) {
            SettingsGroup(tx("upd_tab")) {
                PageRow(Icons.Rounded.SystemUpdate, tx("upd_tab"), app.version, first = true, last = true) { nav.openUpdatesPage() }
            }
        }
        SettingsGroup(tx("set_grp_interface")) {
            PageRow(Icons.Rounded.Palette, L.settingsAppearance, tx("appearance_s"), first = true, last = false) {
                nav.push("settings_appearance") { AppearancePage(it) }
            }
            PageRow(Icons.Rounded.Translate, L.settingsLanguage, supportedLocaleFor(locale).nativeName, first = false, last = false) {
                nav.push("settings_language") { LanguagePage(it) }
            }
            // On a computer the page keeps the animations; the battery part is for phones
            val mobile = PlatformCaps.name != "desktop"
            PageRow(
                if (mobile) Icons.Rounded.BatterySaver else Icons.Rounded.Animation,
                if (mobile) tx("ui_battery_saver") else tx("anim_sec"),
                if (mobile) tx("ui_save_battery_fewer_eff") else tx(when (anim) { 2 -> "anim_none"; 1 -> "anim_reduce"; else -> "anim_full" }),
                first = false, last = true,
            ) { nav.push("settings_battery") { BatterySaverPage(it) } }
        }
        SettingsGroup(tx("set_grp_about")) {
            PageRow(Icons.Rounded.SettingsBackupRestore, tx("bk_title"), tx("bk_row_s"), first = true, last = false) {
                nav.push("settings_backup") { BackupPage(it) }
            }
            PageRow(Icons.Rounded.Info, L.settingsAbout, "${app.name()} ${app.version}", first = false, last = true) {
                nav.push("settings_about") { AboutPage(it) }
            }
        }
    }
}

/** A titled group of the settings home. From Metrolist's SettingsRootGroup. */
@Composable
private fun SettingsGroup(title: String, rows: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp).semantics { heading() },
        )
        Column(verticalArrangement = Arrangement.spacedBy(groupGap())) { rows() }
    }
}

/**
 * One page of the settings home: Metrolist's SettingsNavigationRow (plain icon, title, summary, chevron),
 * a row of a connected group whose corners round fully while pressed. Adapted from Metrolist (C) 2026 Metrolist Project, GPL-3.0.
 */
@Composable
private fun PageRow(icon: ImageVector, title: String, subtitle: String, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptic = rememberHaptics()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val container by animateColorAsState(
        if (pressed) scheme.surfaceContainerHighest else scheme.surfaceContainer,
        label = "settingsRow",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(segmentedGroupShape(first, last, pressed))
            .background(container)
            .clickable(interactionSource = source, indication = LocalIndication.current) { haptic(M3Haptic.Light); onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = scheme.onSurfaceVariant)
    }
}
