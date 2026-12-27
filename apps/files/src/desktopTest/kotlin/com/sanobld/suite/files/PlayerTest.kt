@file:OptIn(ExperimentalTestApi::class)

package com.sanobld.suite.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import com.sanobld.suite.files.ui.MusicControls
import com.sanobld.suite.files.ui.Playback
import com.sanobld.suite.files.ui.VideoControls
import com.sanobld.suite.ui.theme.SuiteTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerTest {
    private var toggled = 0
    private var moved = 0L
    private fun playback() = Playback(true, 63_000, 214_000, 1f, { toggled++ }, { moved = it }, {}, previous = null, next = {}, hasNeighbours = true)

    private fun screen(name: String, width: Int, height: Int, video: Boolean) = filesTest { _, _ -> }.also {
        runDesktopComposeUiTest(width = width, height = height) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    SuiteTheme {
                        Box(Modifier.fillMaxSize().background(Color.Black)) {
                            if (video) VideoControls(true, playback(), onRotate = {})
                            else MusicControls(null, "Ma chanson préférée", "Musique", loved = true, onLove = {}, playback = playback())
                        }
                    }
                }
            }
            onNodeWithContentDescription("Pause").performClick()
            assertEquals(1, toggled)
            if (video) {
                onNodeWithContentDescription("Avancer de 10 s").performClick()
                assertEquals(73_000, moved)
            }
            System.getProperty("suite.shots")?.let {
                ImageIO.write(onAllNodes(isRoot())[0].captureToImage().toAwtImage(), "png", File(it, "files/$name.png").apply { parentFile.mkdirs() })
            }
        }
    }

    @Test
    fun music() = screen("player_music", 411, 891, video = false)

    @Test
    fun video() = screen("player_video", 411, 891, video = true)

    @Test
    fun videoOnItsSide() = screen("player_video_wide", 891, 411, video = true)

    @Test
    fun musicOnItsSide() = screen("player_music_wide", 891, 411, video = false)
}
