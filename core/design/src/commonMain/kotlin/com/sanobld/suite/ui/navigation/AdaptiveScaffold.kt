package com.sanobld.suite.ui.navigation

import com.sanobld.suite.ui.components.M3Overlay
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.SuiteTab
import com.sanobld.suite.core.L
import com.sanobld.suite.core.M3Haptic
import com.sanobld.suite.core.rememberHaptics
import com.sanobld.suite.core.tx
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.theme.AppTooltip
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.M3FadeThroughStack
import com.sanobld.suite.ui.theme.M3Motion
import com.sanobld.suite.ui.theme.m3Clickable

/** Width from which the side rail replaces the bottom bar when the layout is on "auto". */
private val WIDE_BREAKPOINT = 720.dp
private val RAIL_COLLAPSED_WIDTH = 80.dp
private val RAIL_EXPANDED_WIDTH = 240.dp
private val CONTENT_MAX_WIDTH = 1400.dp

/**
 * Chooses between the bottom bar (phone) and the side rail (tablet, desktop).
 *
 * Layout setting: "auto" is the rail from 720 dp, "on" is always the rail, "off" is always the bottom bar.
 * The rail has a settings button. On phones every tab shows a [SettingsButton] in its header.
 *
 * [pageContent] draws one tab. Every visited tab stays composed so it keeps its scroll position.
 * [onEscape] runs on the Escape key and returns true when it closed something.
 * [onRefresh] runs on F5.
 */
@Composable
fun AdaptiveScaffold(
    tabs: List<SuiteTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onEscape: () -> Boolean = { false },
    onRefresh: () -> Unit = {},
    onWideChange: (Boolean) -> Unit = {},
    onSettings: () -> Unit = {},
    pageContent: @Composable (Int) -> Unit,
) {
    val settings = SuiteContainer.instance.settings
    val layoutMode by settings.collectAsState(Prefs.navLayout)
    val showLabels by settings.collectAsState(Prefs.navLabels)
    val savedStyle by settings.collectAsState(Prefs.navStyle)
    val barStyle = if (LocalDesignStyle.current == DesignStyle.Nothing) NavStyle.FLOATING else NavStyle.resolve(savedStyle)
    val collapsed by settings.collectAsState(Prefs.railCollapsed)
    val haptic = rememberHaptics()
    val focusManager = LocalFocusManager.current

    val select: (Int) -> Unit = { index ->
        if (index != selectedIndex) haptic(M3Haptic.Selection)
        focusManager.clearFocus()
        onSelect(index)
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = when (layoutMode) {
            "on" -> true
            "off" -> false
            else -> maxWidth >= WIDE_BREAKPOINT
        } && tabs.size > 1 // One screen only: nothing to switch to, so no rail
        androidx.compose.runtime.SideEffect { onWideChange(wide) }
        if (wide) {
            WideLayout(
                tabs = tabs,
                onSettings = onSettings,
                selectedIndex = selectedIndex,
                collapsed = collapsed,
                onToggleCollapsed = { settings.put(Prefs.railCollapsed, !collapsed) },
                onSelect = select,
                onEscape = onEscape,
                onRefresh = onRefresh,
                pageContent = pageContent,
            )
        } else {
            NarrowLayout(
                tabs = tabs,
                selectedIndex = selectedIndex.coerceIn(0, tabs.size - 1),
                showLabels = showLabels,
                style = barStyle,
                onSelect = select,
                pageContent = pageContent,
            )
        }
    }
}

// ── Phone: bottom bar ────────────────────────────────────────────────────────

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NarrowLayout(
    tabs: List<SuiteTab>,
    selectedIndex: Int,
    showLabels: Boolean,
    style: String,
    onSelect: (Int) -> Unit,
    pageContent: @Composable (Int) -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Style chosen in the Appearance settings (NavStyle)
            // Very large text is held back in the bar only: five labels would all end in dots
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(1.1f)),
            ) {
                // One screen only (a calculator): no bar
                if (tabs.size > 1) when (style) {
                    NavStyle.FLOATING -> ExpressiveTabToolbar(tabs, selectedIndex = selectedIndex, showLabels = showLabels, onSelect = onSelect)
                    NavStyle.DOCKED -> DockedTabBar(tabs, selectedIndex = selectedIndex, showLabels = showLabels, onSelect = onSelect)
                    NavStyle.PILL -> PillTabBar(tabs, selectedIndex = selectedIndex, onSelect = onSelect)
                    NavStyle.MINIMAL -> MinimalTabBar(tabs, selectedIndex = selectedIndex, showLabels = showLabels, onSelect = onSelect)
                    else -> ClassicTabBar(tabs, selectedIndex = selectedIndex, showLabels = showLabels, onSelect = onSelect)
                }
            }
        },
    ) { inner: PaddingValues ->
        // Floating bar: the page goes on under the whole bar and fades out behind it; the pages add
        // the bar's height as space at their end (LocalBottomBarSpace), so nothing stays hidden
        val barSpace = inner.calculateBottomPadding()
        val floating = NavStyle.floats(style) && tabs.size > 1
        DisposableEffect(barSpace) {
            M3Overlay.tabBar = if (tabs.size > 1) barSpace else 0.dp
            onDispose { M3Overlay.tabBar = 0.dp }
        }
        Box(Modifier.fillMaxSize().padding(bottom = if (floating) 0.dp else barSpace)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalBottomBarSpace provides if (floating) barSpace + 8.dp else 0.dp) {
            TabsStatusBar(selectedIndex) {
                M3FadeThroughStack(
                    index = selectedIndex,
                    count = tabs.size,
                    modifier = Modifier.fillMaxSize(),
                ) { page -> pageContent(page) }
            }
            }
        }
    }
}

/** Room taken by the floating bar at the bottom: tab pages add it at the end of their lists. */
val LocalBottomBarSpace = androidx.compose.runtime.compositionLocalOf { 0.dp }

/**
 * The original bottom bar (Material 3 Expressive short navigation bar), refreshed: tinted container
 * with a thin top divider, pill indicator in the secondary container colour, and the icon of the
 * selected tab pops a little when chosen.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ClassicTabBar(tabs: List<SuiteTab>, selectedIndex: Int, showLabels: Boolean, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column {
        androidx.compose.material3.HorizontalDivider(thickness = 1.dp, color = scheme.outlineVariant.copy(alpha = 0.35f))
        ShortNavigationBar(containerColor = scheme.surfaceContainer) {
            for (i in 0 until tabs.size) {
                val tab = tabs[i]
                val selected = i == selectedIndex
                val pop by androidx.compose.animation.core.animateFloatAsState(
                    if (selected) 1f else 0f,
                    MaterialTheme.motionScheme.fastSpatialSpec(),
                    label = "tabPop",
                )
                ShortNavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(i) },
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.filled else tab.outlined,
                            contentDescription = tab.label(),
                            modifier = Modifier.graphicsLayer {
                                val k = 1f + 0.12f * pop * (1f - pop) * 4f
                                scaleX = k
                                scaleY = k
                            },
                        )
                    },
                    label = if (showLabels) {
                        {
                            Text(
                                tab.label(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    } else {
                        null
                    },
                    colors = ShortNavigationBarItemDefaults.colors(
                        selectedIconColor = scheme.onSecondaryContainer,
                        selectedTextColorTopIconPosition = scheme.onSurface,
                        selectedTextColorStartIconPosition = scheme.onSurface,
                        selectedIndicatorColor = scheme.secondaryContainer,
                        unselectedIconColor = scheme.onSurfaceVariant,
                        unselectedTextColor = scheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/**
 * Material 3 Expressive floating toolbar used as the tab bar (as in Tomato): a vibrant pill that
 * floats above the bottom edge, one round toggle button per tab. The selected tab grows into a
 * filled pill that shows its name (when labels are on), the others stay icon only.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveTabToolbar(tabs: List<SuiteTab>, selectedIndex: Int, showLabels: Boolean, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    // Nothing: a neutral capsule. Material You: tinted with the accent.
    val nothing = LocalDesignStyle.current == DesignStyle.Nothing
    val bar = if (nothing) scheme.surfaceContainerHigh else scheme.primaryContainer
    val onBar = if (nothing) scheme.onSurface else scheme.onPrimaryContainer
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            // Soft fade under the bar (clear at the top, the page colour at the bottom edge)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    // Only a fade: clear at the top, getting stronger down to the very bottom (no solid band)
                    0f to scheme.surface.copy(alpha = 0f), 0.5f to scheme.surface.copy(alpha = 0.3f),
                    0.8f to scheme.surface.copy(alpha = 0.6f), 1f to scheme.surface.copy(alpha = 0.85f),
                ),
            )
            .padding(top = 20.dp, bottom = bottomInset + 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Narrow phones: icons only, so the five tabs always fit.
        val roomForLabel = maxWidth >= 390.dp
        HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(
                toolbarContainerColor = bar,
                toolbarContentColor = onBar,
            ),
        ) {
            for (i in 0 until tabs.size) {
                val tab = tabs[i]
                val selected = i == selectedIndex
                AppTooltip(tab.label()) {
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { onSelect(i) },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = bar,
                            contentColor = onBar,
                            checkedContainerColor = scheme.primary,
                            checkedContentColor = scheme.onPrimary,
                        ),
                        shapes = ToggleButtonShapes(CircleShape, CircleShape, CircleShape),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(52.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (selected) tab.filled else tab.outlined,
                                contentDescription = tab.label(),
                            )
                            AnimatedVisibility(
                                visible = selected && showLabels && roomForLabel,
                                enter = expandHorizontally(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                                exit = shrinkHorizontally(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                            ) {
                                Text(
                                    text = tab.label(),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── Tablet and desktop: side rail ────────────────────────────────────────────

@Composable
private fun WideLayout(
    tabs: List<SuiteTab>,
    onSettings: () -> Unit,
    selectedIndex: Int,
    collapsed: Boolean,
    onToggleCollapsed: () -> Unit,
    onSelect: (Int) -> Unit,
    onEscape: () -> Boolean,
    onRefresh: () -> Unit,
    pageContent: @Composable (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val railWidth by animateDpAsState(
        targetValue = if (collapsed) RAIL_COLLAPSED_WIDTH else RAIL_EXPANDED_WIDTH,
        animationSpec = tween(300, easing = M3Motion.Emphasized),
        label = "railWidth",
    )
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Some platforms refuse focus before the first layout. The shortcuts then wait for a click.
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.surfaceContainer)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val command = event.isCtrlPressed || event.isMetaPressed
                when {
                    // Ctrl + 1 to 5, for the tabs this app has
                    command && tabKeys.indexOf(event.key) in tabs.indices -> { onSelect(tabKeys.indexOf(event.key)); true }
                    event.key == Key.Escape -> onEscape()
                    event.key == Key.F5 -> { onRefresh(); true }
                    else -> false
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            // Rail
            Column(
                Modifier
                    .width(railWidth)
                    .fillMaxHeight(),
            ) {
                Spacer(Modifier.height(4.dp))
                // Destinations: centred in the free space, and scrollable on a very short window.
                Box(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    SideRail(
                        tabs = tabs,
                        selectedIndex = selectedIndex,
                        collapsed = collapsed,
                        railWidth = railWidth,
                        onSelected = onSelect,
                    )
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AppTooltip(L.settingsTitle) {
                        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = L.settingsTitle) }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
                    val tip = if (collapsed) tx("rail_expand") else tx("rail_collapse")
                    AppTooltip(tip) {
                        IconButton(onClick = onToggleCollapsed) {
                            Icon(
                                imageVector = if (collapsed) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
                                contentDescription = tip,
                            )
                        }
                    }
                }
            }

            // Content: a rounded panel, like the Material 3 tablet layout.
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 0.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(scheme.surface),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize()) {
                    TabsStatusBar(selectedIndex) {
                        M3FadeThroughStack(
                            index = selectedIndex,
                            count = tabs.size,
                            modifier = Modifier.fillMaxSize(),
                        ) { page -> pageContent(page) }
                    }
                }
            }
        }
    }
}

private val tabKeys = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five)

/** Every entry is a full width pill: icon and label inside the same highlight, 52 dp high. */
@Composable
private fun SideRail(
    tabs: List<SuiteTab>,
    selectedIndex: Int,
    collapsed: Boolean,
    railWidth: Dp,
    onSelected: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val labelAlpha by animateFloatAsState(
        targetValue = if (collapsed) 0f else 1f,
        animationSpec = tween(200),
        label = "railLabel",
    )
    Column(
        Modifier.padding(horizontal = 12.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for ((i, tab) in tabs.withIndex()) {
            val selected = i == selectedIndex
            val container by animateColorAsState(
                targetValue = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
                animationSpec = tween(250, easing = M3Motion.EmphasizedDecelerate),
                label = "railPill",
            )
            val content = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
            val entry: @Composable () -> Unit = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .m3Clickable(
                            onClick = { onSelected(i) },
                            shape = CircleShape,
                            role = Role.Tab,
                        )
                        .clip(CircleShape)
                        .background(container),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(16.dp))
                        Icon(
                            imageVector = if (selected) tab.filled else tab.outlined,
                            contentDescription = tab.label(),
                            tint = content,
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = tab.label(),
                            color = content,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.width(maxOf(railWidth - 24.dp - 54.dp, 0.dp)).alpha(labelAlpha),
                        )
                    }
                }
            }
            if (collapsed) AppTooltip(tab.label(), content = entry) else entry()
        }
    }
}

/**
 * Solid bar under the system status bar once a tab is scrolled, as in the original app:
 * the content no longer runs under the clock.
 */
@Composable
private fun TabsStatusBar(selectedIndex: Int, content: @Composable () -> Unit) {
    com.sanobld.suite.ui.components.ScrollStatusBarHost(
        color = com.sanobld.suite.ui.theme.m3TopBarColor(MaterialTheme.colorScheme),
        resetToken = selectedIndex,
        content = content,
    )
}
