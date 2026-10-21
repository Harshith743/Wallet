package com.ivy.creditcards.details

import com.ivy.data.model.CardNetwork

private const val AmexCvvMask = "XXXX"
private const val DefaultCvvMask = "XXX"

/** The placeholder shown for a hidden CVV: four characters on Amex (CID), three elsewhere. */
fun cvvMask(network: CardNetwork): String = if (network == CardNetwork.AMEX) AmexCvvMask else DefaultCvvMask
