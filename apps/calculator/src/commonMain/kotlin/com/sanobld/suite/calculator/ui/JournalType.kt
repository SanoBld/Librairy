package com.sanobld.suite.calculator.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.sanobld.suite.SuiteContainer
import com.sanobld.suite.data.Prefs
import com.sanobld.suite.data.collectAsState
import com.sanobld.suite.ui.theme.DesignStyle
import com.sanobld.suite.ui.theme.LocalDesignStyle
import com.sanobld.suite.ui.theme.LocalNothingFonts
import com.sanobld.suite.ui.theme.NothingFigures
import com.sanobld.suite.ui.theme.NothingFonts

/**
 * Nothing style with the newspaper writing turned on (for the big numbers or for the titles): in the calculator it
 * is everywhere, keys and results included.
 */
@Composable
fun JournalType(content: @Composable () -> Unit) {
    val settings = SuiteContainer.instance.settings
    val figures by settings.collectAsState(Prefs.nothingFigures)
    val titles by settings.collectAsState(Prefs.nothingSerifTitles)
    val on = LocalDesignStyle.current == DesignStyle.Nothing && (titles || figures == NothingFigures.Serif.key)
    // Always the same tree, on or off: the screen keeps what it holds when the choice changes
    val fonts = LocalNothingFonts.current
    val serif = fonts.serif
    val chosen = remember(on, fonts) { if (on) NothingFonts(serif, serif, serif, serif) else fonts }
    val type = MaterialTheme.typography
    val look = remember(on, type, serif) { if (on) type.all(serif) else type }
    CompositionLocalProvider(LocalNothingFonts provides chosen) {
        MaterialTheme(typography = look, content = content)
    }
}

private fun Typography.all(family: FontFamily): Typography {
    fun TextStyle.of() = copy(fontFamily = family, letterSpacing = TextStyle.Default.letterSpacing)
    return copy(
        displayLarge = displayLarge.of(), displayMedium = displayMedium.of(), displaySmall = displaySmall.of(),
        headlineLarge = headlineLarge.of(), headlineMedium = headlineMedium.of(), headlineSmall = headlineSmall.of(),
        titleLarge = titleLarge.of(), titleMedium = titleMedium.of(), titleSmall = titleSmall.of(),
        bodyLarge = bodyLarge.of(), bodyMedium = bodyMedium.of(), bodySmall = bodySmall.of(),
        labelLarge = labelLarge.of(), labelMedium = labelMedium.of(), labelSmall = labelSmall.of(),
    )
}
