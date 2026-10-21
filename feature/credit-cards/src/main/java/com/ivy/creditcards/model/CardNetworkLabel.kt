package com.ivy.creditcards.model

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.ivy.data.model.CardNetwork
import com.ivy.ui.R

/** The network's name as shown to the user (the card face keeps its stylised wordmark). */
@Composable
fun CardNetwork.label(): String = when (this) {
    CardNetwork.VISA -> "Visa"
    CardNetwork.MASTERCARD -> "Mastercard"
    CardNetwork.RUPAY -> "RuPay"
    CardNetwork.AMEX -> "American Express"
    CardNetwork.DINERS -> "Diners Club"
    CardNetwork.DISCOVER -> "Discover"
    CardNetwork.UNKNOWN -> stringResource(R.string.network_unknown)
}
