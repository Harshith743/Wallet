package com.ivy.accounts

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.ivy.ui.testing.PaparazziScreenshotTest
import com.ivy.ui.testing.PaparazziTheme
import com.ivy.ui.testing.ScreenshotConfig
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class AccountsTabPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot accountTab nonCompact composable`() {
        snapshot(theme) {
            AccountsTabNonCompactUITest(theme == PaparazziTheme.Dark)
        }
    }

    @Test
    fun `snapshot accountTab compact composable`() {
        snapshot(theme) {
            AccountsTabCompactUITest(theme == PaparazziTheme.Dark)
        }
    }

    @Test
    fun `snapshot accountTab creditCards composable`() {
        snapshot(theme) {
            AccountsTabCreditCardsUITest(theme == PaparazziTheme.Dark)
        }
    }

    @Test
    fun `snapshot accountTab drawer expanded composable`() {
        snapshot(theme) {
            AccountsTabNonCompactUITest(theme == PaparazziTheme.Dark, drawerExpanded = true)
        }
    }

    @Test
    fun `snapshot accountTab creditCards drawer expanded composable`() {
        snapshot(theme) {
            AccountsTabCreditCardsUITest(theme == PaparazziTheme.Dark, drawerExpanded = true)
        }
    }

    @Test
    fun `snapshot accountTab creditCards empty composable`() {
        snapshot(theme) {
            AccountsTabCreditCardsUITest(theme == PaparazziTheme.Dark, empty = true)
        }
    }

    @Test
    fun `snapshot accountTab creditCards large font composable`() {
        snapshot(theme, ScreenshotConfig.LargeFont) {
            AccountsTabCreditCardsUITest(theme == PaparazziTheme.Dark)
        }
    }

    @Test
    fun `snapshot accountTab creditCards narrow composable`() {
        snapshot(theme, ScreenshotConfig.Narrow) {
            AccountsTabCreditCardsUITest(theme == PaparazziTheme.Dark)
        }
    }
}
