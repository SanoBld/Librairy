package com.sanobld.suite.ui.theme

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * How a picked element looks, and how the rows of a group sit together. One place for every app.
 * Material You follows LastStats (a tinted container, 4 dp between rows). Nothing follows Nothing OS 5: a picked
 * element gets a thin ring of the text colour, and the rows of a group are one card cut by thin lines.
 */

@Composable
fun selectedContainerColor() = MaterialTheme.colorScheme.primaryContainer

@Composable
fun Modifier.selectionRing(selected: Boolean, shape: Shape): Modifier =
    if (selected && LocalDesignStyle.current == DesignStyle.Nothing) border(1.5.dp, MaterialTheme.colorScheme.onSurface, shape) else this

/** Space between two rows of a grouped list. */
@Composable
fun groupGap(): Dp = if (LocalDesignStyle.current == DesignStyle.Nothing) 1.dp else 4.dp
