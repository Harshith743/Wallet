package com.ivy.creditcards.details

import com.ivy.data.model.CardNetwork
import io.kotest.matchers.shouldBe
import org.junit.Test

class CvvMaskTest {
    @Test
    fun `amex masks four digits, every other network three`() {
        cvvMask(CardNetwork.AMEX) shouldBe "XXXX"
        CardNetwork.entries.filter { it != CardNetwork.AMEX }.forEach { network ->
            cvvMask(network) shouldBe "XXX"
        }
    }
}
