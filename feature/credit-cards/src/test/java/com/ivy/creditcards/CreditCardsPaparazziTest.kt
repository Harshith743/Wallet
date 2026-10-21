package com.ivy.creditcards

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.ivy.creditcards.preview.CreditCardDetailsUiTest
import com.ivy.creditcards.preview.CreditCardPaymentsUiTest
import com.ivy.creditcards.preview.CreditCardsContentUiTest
import com.ivy.creditcards.preview.EditCreditCardUiTest
import com.ivy.ui.testing.PaparazziScreenshotTest
import com.ivy.ui.testing.PaparazziTheme
import com.ivy.ui.testing.ScreenshotConfig
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class CreditCardsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    private val dark get() = theme == PaparazziTheme.Dark

    @Test
    fun `snapshot cards collapsed`() {
        snapshot(theme) { CreditCardsContentUiTest(dark = dark, expanded = false) }
    }

    @Test
    fun `snapshot cards expanded`() {
        snapshot(theme) { CreditCardsContentUiTest(dark = dark, expanded = true) }
    }

    @Test
    fun `snapshot cards revealed`() {
        snapshot(theme) { CreditCardsContentUiTest(dark = dark, expanded = false, revealed = true) }
    }

    @Test
    fun `snapshot cards empty`() {
        snapshot(theme) { CreditCardsContentUiTest(dark = dark, expanded = false, empty = true) }
    }

    @Test
    fun `snapshot cards loading`() {
        snapshot(theme) { CreditCardsContentUiTest(dark = dark, expanded = false, loading = true) }
    }

    @Test
    fun `snapshot edit add`() {
        snapshot(theme) { EditCreditCardUiTest(dark = dark, isEdit = false) }
    }

    @Test
    fun `snapshot edit errors`() {
        snapshot(theme) { EditCreditCardUiTest(dark = dark, isEdit = false, withErrors = true) }
    }

    @Test
    fun `snapshot edit design colour`() {
        snapshot(theme) { EditCreditCardUiTest(dark = dark, isEdit = false, colourDesign = true) }
    }

    @Test
    fun `snapshot edit design photo missing`() {
        snapshot(theme) { EditCreditCardUiTest(dark = dark, isEdit = true, photoMissing = true) }
    }

    @Test
    fun `snapshot edit existing`() {
        snapshot(theme) { EditCreditCardUiTest(dark = dark, isEdit = true) }
    }

    @Test
    fun `snapshot edit loading`() {
        snapshot(theme) { EditCreditCardUiTest(dark = dark, isEdit = true, loading = true) }
    }

    @Test
    fun `snapshot payments list`() {
        snapshot(theme) { CreditCardPaymentsUiTest(dark = dark, empty = false) }
    }

    @Test
    fun `snapshot payments empty`() {
        snapshot(theme) { CreditCardPaymentsUiTest(dark = dark, empty = true) }
    }

    @Test
    fun `snapshot details hidden`() {
        snapshot(theme) { CreditCardDetailsUiTest(dark = dark, revealed = false) }
    }

    @Test
    fun `snapshot details revealed`() {
        snapshot(theme) { CreditCardDetailsUiTest(dark = dark, revealed = true) }
    }

    @Test
    fun `snapshot details more`() {
        snapshot(theme) { CreditCardDetailsUiTest(dark = dark, revealed = false, moreExpanded = true) }
    }

    @Test
    fun `snapshot details loading`() {
        snapshot(theme) { CreditCardDetailsUiTest(dark = dark, revealed = false, loading = true) }
    }

    @Test
    fun `snapshot cards collapsed large font`() {
        snapshot(theme, ScreenshotConfig.LargeFont) { CreditCardsContentUiTest(dark = dark, expanded = false) }
    }

    @Test
    fun `snapshot cards collapsed narrow`() {
        snapshot(theme, ScreenshotConfig.Narrow) { CreditCardsContentUiTest(dark = dark, expanded = false) }
    }

    @Test
    fun `snapshot cards revealed narrow`() {
        snapshot(theme, ScreenshotConfig.Narrow) {
            CreditCardsContentUiTest(dark = dark, expanded = false, revealed = true)
        }
    }

    @Test
    fun `snapshot edit add large font`() {
        snapshot(theme, ScreenshotConfig.LargeFont) { EditCreditCardUiTest(dark = dark, isEdit = false) }
    }

    @Test
    fun `snapshot details hidden large font`() {
        snapshot(theme, ScreenshotConfig.LargeFont) { CreditCardDetailsUiTest(dark = dark, revealed = false) }
    }
}
