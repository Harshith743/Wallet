package com.ivy.ui.testing

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.ivy.design.system.IvyMaterial3Theme
import org.junit.Before
import org.junit.Rule
import java.util.Locale

/**
 * The device a snapshot renders on: the default phone (Pixel 6 Pro), the same phone at a
 * large font scale (1.3, the "Large" accessibility setting), or a narrow 360 dp-wide phone.
 */
enum class ScreenshotConfig {
    Default,
    LargeFont,
    Narrow,
}

private const val LargeFontScale = 1.3f

open class PaparazziScreenshotTest {

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO,
        showSystemUi = true,
        maxPercentDifference = 0.005
    )

    protected fun snapshot(
        theme: PaparazziTheme,
        config: ScreenshotConfig = ScreenshotConfig.Default,
        content: @Composable () -> Unit,
    ) {
        if (config != ScreenshotConfig.Default) {
            paparazzi.unsafeUpdateConfig(deviceConfig = config.deviceConfig())
        }
        paparazzi.snapshot {
            IvyMaterial3Theme(
                dark = when (theme) {
                    PaparazziTheme.Light -> false
                    PaparazziTheme.Dark -> true
                },
                isTrueBlack = false
            ) {
                content()
            }
        }
    }
}

private fun ScreenshotConfig.deviceConfig(): DeviceConfig = when (this) {
    ScreenshotConfig.Default -> DeviceConfig.PIXEL_6_PRO
    ScreenshotConfig.LargeFont -> DeviceConfig.PIXEL_6_PRO.copy(fontScale = LargeFontScale)
    // 1080 x 1920 at xxhdpi = 360 x 640 dp
    ScreenshotConfig.Narrow -> DeviceConfig.NEXUS_5
}

enum class PaparazziTheme {
    Light, Dark
}
