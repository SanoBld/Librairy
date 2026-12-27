package com.sanobld.suite.maps.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A speed bump as it is seen from the side: a hump on the road, and the arrow of the jolt above it. */
internal val BumpIcon: ImageVector by lazy {
    ImageVector.Builder("Bump", 24.dp, 24.dp, 24f, 24f).path(fill = SolidColor(Color.Black)) {
        moveTo(1.5f, 17f)
        horizontalLineTo(4f)
        curveTo(7f, 17f, 7.5f, 11f, 12f, 11f)
        curveTo(16.5f, 11f, 17f, 17f, 20f, 17f)
        horizontalLineTo(22.5f)
        verticalLineTo(20.5f)
        horizontalLineTo(1.5f)
        close()
        moveTo(12f, 2.5f)
        lineTo(16f, 7f)
        horizontalLineTo(13.4f)
        verticalLineTo(9f)
        horizontalLineTo(10.6f)
        verticalLineTo(7f)
        horizontalLineTo(8f)
        close()
    }.build()
}
