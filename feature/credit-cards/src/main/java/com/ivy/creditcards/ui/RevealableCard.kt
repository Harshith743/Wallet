@file:OptIn(ExperimentalFoundationApi::class)

package com.ivy.creditcards.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.ivy.creditcards.model.CreditCardUi
import com.ivy.ui.R
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

enum class RevealValue {
    Closed,
    Open,
}

object RevealDefaults {
    /** How far the face slides left, as a fraction of its width. */
    const val OpenFraction = 0.55f

    /** Fraction of the travel after which a release settles on the far anchor. */
    const val PositionalThreshold = 0.4f
    val VelocityThreshold: Dp = 125.dp
}

data class RevealCallbacks(
    val onClick: () -> Unit,
    val onReveal: () -> Unit,
    val onCloseReveal: () -> Unit,
    val onPayNow: () -> Unit,
)

/**
 * A card face that slides left to reveal [actions] behind it (swipe left to open,
 * swipe right to close) and reports settled reveal changes to the
 * caller. Opening is always user-driven; the caller closes it by flipping [revealed].
 * With [revealEnabled] false the card is tap-only and [actions] is not composed.
 * [dim] (0..1) darkens the face inside its rounded shape; it is read while drawing.
 * For accessibility the face is one button described by [contentDescription], with a custom
 * action that opens or closes the quick actions (the grid behind a closed card is hidden from
 * accessibility services). [openOffsetPx] is how far (negative) the face slides when open; the
 * caller knows the card width, so the card needs no layout pass of its own to find it.
 */
@Composable
fun RevealableCard(
    card: CreditCardUi,
    revealed: Boolean,
    contentDescription: String,
    openOffsetPx: Float,
    callbacks: RevealCallbacks,
    modifier: Modifier = Modifier,
    showPayNow: Boolean = false,
    revealEnabled: Boolean = true,
    dim: () -> Float = { 0f },
    actions: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val openOffset = openOffsetPx
        val state = remember {
            AnchoredDraggableState(
                initialValue = if (revealed) RevealValue.Open else RevealValue.Closed,
                anchors = revealAnchors(openOffset),
                positionalThreshold = { distance -> distance * RevealDefaults.PositionalThreshold },
                velocityThreshold = { with(density) { RevealDefaults.VelocityThreshold.toPx() } },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
        LaunchedEffect(openOffset) {
            state.updateAnchors(revealAnchors(openOffset), state.targetValue)
        }
        val current by rememberUpdatedState(callbacks)
        val isOpen = state.currentValue == RevealValue.Open
        val accessibilityActions = rememberRevealActions(
            enabled = revealEnabled,
            isOpen = isOpen,
            toggle = { open -> state.animateTo(if (open) RevealValue.Open else RevealValue.Closed) },
        )
        val faceDescription = contentDescription

        if (revealEnabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(RevealDefaults.OpenFraction)
                    .graphicsLayer { alpha = revealProgress(state.requireOffset(), openOffset) }
                    // Invisible behind a closed card, so hidden from accessibility services too
                    .then(if (isOpen) Modifier else Modifier.clearAndSetSemantics {}),
            ) {
                actions()
            }
        }
        CreditCardFace(
            card = card,
            modifier = Modifier
                .offset { IntOffset(state.requireOffset().roundToInt(), 0) }
                // Clip before the gesture/click modifiers so touch feedback follows the rounded face
                .clip(RoundedCornerShape(CreditCardFaceDefaults.CornerRadius))
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    this.contentDescription = faceDescription
                    customActions = accessibilityActions
                }
                .drawWithContent {
                    drawContent()
                    val amount = dim()
                    if (amount > 0f) drawRect(Color.Black.copy(alpha = amount))
                }
                .anchoredDraggable(state, Orientation.Horizontal, enabled = revealEnabled)
                .clickable {
                    if (state.currentValue == RevealValue.Open) current.onCloseReveal() else current.onClick()
                },
            showPayNow = showPayNow,
            onPayNow = { current.onPayNow() },
        )

        // Caller -> card: only ever closes; opening comes from the drag
        LaunchedEffect(revealed) {
            if (!revealed && state.currentValue != RevealValue.Closed) {
                state.animateTo(RevealValue.Closed)
            }
        }
        // Card -> caller: settled value changes (drop the initial emission)
        LaunchedEffect(state) {
            snapshotFlow { state.currentValue }
                .drop(1)
                .collect { value ->
                    if (value == RevealValue.Open) current.onReveal() else current.onCloseReveal()
                }
        }
    }
}

/**
 * The accessibility action that opens or closes the quick actions, since the reveal itself is a
 * drag: it animates the card to the other anchor and the settled value reaches the caller as usual.
 */
@Composable
private fun rememberRevealActions(
    enabled: Boolean,
    isOpen: Boolean,
    toggle: suspend (open: Boolean) -> Unit,
): List<CustomAccessibilityAction> {
    val scope = rememberCoroutineScope()
    val label = stringResource(if (isOpen) R.string.hide_quick_actions else R.string.quick_actions)
    val currentToggle by rememberUpdatedState(toggle)
    return remember(enabled, isOpen, label) {
        if (!enabled) {
            emptyList()
        } else {
            listOf(
                CustomAccessibilityAction(label) {
                    scope.launch { currentToggle(!isOpen) }
                    true
                }
            )
        }
    }
}

private fun revealAnchors(openOffset: Float): DraggableAnchors<RevealValue> = DraggableAnchors {
    RevealValue.Closed at 0f
    RevealValue.Open at openOffset
}

/** 0 when closed, 1 when fully open. Not [AnchoredDraggableState.progress], which is 1 at any settled anchor. */
private fun revealProgress(offset: Float, openOffset: Float): Float =
    if (openOffset == 0f) 0f else (offset / openOffset).coerceIn(0f, 1f)
