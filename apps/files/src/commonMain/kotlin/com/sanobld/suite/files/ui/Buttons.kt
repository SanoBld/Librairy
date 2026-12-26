package com.sanobld.suite.files.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sanobld.suite.ui.components.M3Corners
import com.sanobld.suite.ui.components.M3PressRow
import com.sanobld.suite.ui.components.M3TonalButton

/** One button of a [GluedBar]. [text] takes the place of the icon; [menu] opens under the button. */
class Glued(
    val icon: ImageVector?,
    val label: String,
    val enabled: Boolean = true,
    val text: String? = null,
    val menu: List<MenuAction>? = null,
    val run: () -> Unit = {},
)

/**
 * The buttons of LastStats: glued together, round at both ends of the group, and the pressed one widens while its
 * neighbours give way.
 */
@Composable
fun GluedBar(buttons: List<Glued>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    M3PressRow(modifier, fill = false, spacing = 3.dp, expandedRatio = 0.3f, minGrowth = 14.dp) {
        buttons.forEachIndexed { i, b ->
            val start = if (i == 0) 24.dp else 8.dp
            val end = if (i == buttons.lastIndex) 24.dp else 8.dp
            var open by remember { mutableStateOf(false) }
            Box(Modifier.ownWidth().semantics { contentDescription = b.label }, propagateMinConstraints = true) {
                M3TonalButton(
                    onClick = if (!b.enabled) null else ({ if (b.menu != null) open = true else b.run() }),
                    width = 52.dp, height = 48.dp, radius = M3Corners(start, end, end, start),
                    padding = PaddingValues(0.dp), color = scheme.secondaryContainer,
                ) {
                    val tint = scheme.onSecondaryContainer.copy(alpha = if (b.enabled) 1f else 0.4f)
                    if (b.text != null) Text(b.text, Modifier.align(Alignment.Center), color = tint, style = MaterialTheme.typography.labelLarge)
                    else if (b.icon != null) Icon(b.icon, null, tint = tint, modifier = Modifier.align(Alignment.Center).size(23.dp))
                }
                if (b.menu != null) Box { ActionMenu(open, { open = false }, b.menu) }
            }
        }
    }
}
