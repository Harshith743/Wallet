package com.ivy.ui.a11y

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The Material minimum touch target. */
val MinimumTouchTarget: Dp = 48.dp

/** At least [MinimumTouchTarget] in both directions. */
fun Modifier.minimumTouchTarget(): Modifier = sizeIn(minWidth = MinimumTouchTarget, minHeight = MinimumTouchTarget)

/**
 * A [visual]-sized slot whose larger, centred child may overflow it: a 48 dp clickable can wrap a
 * 16 dp icon without changing the layout around it. Compose hit-tests outside a parent's bounds
 * unless a clipping layer sits in between, so keep the overflow inside the nearest clipped ancestor.
 */
fun Modifier.touchTargetHalo(visual: Dp): Modifier = size(visual).wrapContentSize(unbounded = true)
