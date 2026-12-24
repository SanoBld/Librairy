@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.weather

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performSemanticsAction
import com.sanobld.suite.ui.theme.DesignStyle
import kotlin.random.Random
import kotlin.test.Test

/** Presses whatever can be pressed, many times, in no order: nothing may stop the app. The seed is fixed. */
class StressTest {
    private fun run(style: DesignStyle, width: Int, height: Int, seed: Int, places: Boolean = true) {
        val source = FakeSource().apply { alerts = listOf(DemoAlert) }
        weatherTest(source, if (places) listOf(Paris, Tokyo, NewYork) else emptyList(), style, width = width, height = height) {
            val random = Random(seed)
            val done = ArrayList<String>()
            repeat(25) { i ->
                // Sometimes the network goes away, or comes back
                if (i % 17 == 16) source.fail = if (source.fail == null) java.io.IOException("offline") else null
                val pressable = SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
                val count = onAllNodes(pressable).fetchSemanticsNodes().size
                if (count == 0) return@repeat
                val at = random.nextInt(count)
                val node = onAllNodes(pressable)[at]
                done += node.fetchSemanticsNode().config.toString().take(120)
                try {
                    node.performSemanticsAction(SemanticsActions.OnClick)
                    settle(if (i % 3 == 0) 90 else 300) // Short: often pressed again while still moving
                    onAllNodes(isRoot()).fetchSemanticsNodes()
                } catch (e: Throwable) {
                    throw AssertionError("$style ${width}x$height, step $i, after:\n" + done.takeLast(8).joinToString("\n"), e)
                }
            }
        }
    }

    @Test fun materialPhone() = run(DesignStyle.Material, 411, 891, 1)
    @Test fun nothingPhone() = run(DesignStyle.Nothing, 411, 891, 2)
    @Test fun materialWide() = run(DesignStyle.Material, 1280, 800, 3)
    @Test fun nothingWide() = run(DesignStyle.Nothing, 1280, 800, 4)
    @Test fun nothingWithoutPlaces() = run(DesignStyle.Nothing, 411, 891, 5, places = false)
}
