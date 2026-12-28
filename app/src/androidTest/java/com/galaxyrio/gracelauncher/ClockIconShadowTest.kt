package com.galaxyrio.gracelauncher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.galaxyrio.gracelauncher.data.ClockBattery
import com.galaxyrio.gracelauncher.ui.home.ClockBatteryContent
import com.galaxyrio.gracelauncher.ui.theme.LauncherBatteryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ClockIconShadowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun batteryIconIsDrawnWithTheTextShadow() {
        val shadow = Shadow(Color.Red, Offset(6f, 6f), 0f)
        compose.setContent {
            Box(Modifier.background(Color.Black).padding(12.dp).testTag("battery")) {
                ClockBatteryContent(LauncherBatteryState(80, isCharging = false),
                    ClockBattery(showIcon = true, showPercentage = false),
                    TextStyle(fontSize = 40.sp, shadow = shadow), Color.White)
            }
        }
        val pixels = compose.onNodeWithTag("battery").captureToImage().toPixelMap()
        val shadowPixels = (0 until pixels.width).sumOf { x ->
            (0 until pixels.height).count { y -> pixels[x, y].let { it.red > 0.8f && it.green < 0.2f && it.blue < 0.2f } }
        }
        assertTrue("no shadow pixels around the battery icon", shadowPixels > 20)
    }

    @Test fun batteryStatusColorsFollowTheSetting() {
        var config by mutableStateOf(ClockBattery(showIcon = true, statusColors = true))
        compose.setContent {
            Box(Modifier.background(Color.Black).padding(12.dp).testTag("battery")) {
                ClockBatteryContent(LauncherBatteryState(40, isCharging = false, isPowerSave = true),
                    config, TextStyle(fontSize = 40.sp), Color.White)
            }
        }
        fun amberPixels() = compose.onNodeWithTag("battery").captureToImage().toPixelMap().let { pixels ->
            (0 until pixels.width).sumOf { x ->
                (0 until pixels.height).count { y -> pixels[x, y].let { it.red > 0.8f && it.blue < 0.2f } }
            }
        }
        assertTrue("battery saver should tint the battery amber", amberPixels() > 20)
        compose.runOnIdle { config = config.copy(statusColors = false) }
        assertEquals("battery should keep the text color when status colors are off", 0, amberPixels())

        assertFalse(ClockBattery.decode(config.json()).statusColors)
        assertFalse(ClockBattery.decode(org.json.JSONObject()).statusColors)
    }
}
