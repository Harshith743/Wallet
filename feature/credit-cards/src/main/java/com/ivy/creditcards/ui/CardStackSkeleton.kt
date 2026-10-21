package com.ivy.creditcards.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.ivy.design.l0_system.UI

/**
 * What the cards segment shows while the cards load: a card-shaped placeholder plus the
 * room the "View details" pill takes, so the page keeps its height when the first card
 * arrives. Deliberately static (no shimmer) so screenshot tests stay deterministic.
 */
@Composable
fun CardStackSkeleton(
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(CreditCardFaceDefaults.AspectRatio)
                .clip(RoundedCornerShape(CreditCardFaceDefaults.CornerRadius))
                .background(UI.colors.medium)
        )
        Spacer(Modifier.height(CardStackLayout.PillRow))
    }
}
