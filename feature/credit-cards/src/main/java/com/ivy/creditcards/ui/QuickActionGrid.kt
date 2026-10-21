package com.ivy.creditcards.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ivy.data.model.AccountId
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.ui.R
import com.ivy.ui.a11y.minimumTouchTarget

data class QuickActionCallbacks(
    val onMarkAsPaid: (AccountId) -> Unit,
    val onPaymentHistory: (AccountId) -> Unit,
    val onRecentSpends: (AccountId) -> Unit,
    val onViewDetails: (AccountId) -> Unit,
    val onEdit: (AccountId) -> Unit,
    val onDelete: (AccountId) -> Unit,
)

private val ButtonSize: Dp = 40.dp
private const val LabelMaxLines = 2

/**
 * The 2 x 3 grid of circular actions revealed behind a swiped card. The three cells of a row
 * share the drawer's width (so the grid fits a 360 dp phone) and each button has a 48 dp target
 * around its 40 dp circle.
 */
@Composable
fun QuickActionGrid(
    cardId: AccountId,
    callbacks: QuickActionCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            QuickAction(R.drawable.ic_check, R.string.mark_as_paid) { callbacks.onMarkAsPaid(cardId) }
            QuickAction(R.drawable.ic_time, R.string.payment_history) { callbacks.onPaymentHistory(cardId) }
            QuickAction(R.drawable.ic_statistics_s, R.string.recent_spends) { callbacks.onRecentSpends(cardId) }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            QuickAction(R.drawable.ic_vue_security_eye, R.string.view_details) { callbacks.onViewDetails(cardId) }
            QuickAction(R.drawable.ic_edit, R.string.edit) { callbacks.onEdit(cardId) }
            QuickAction(R.drawable.ic_delete, R.string.delete) { callbacks.onDelete(cardId) }
        }
    }
}

@Composable
private fun RowScope.QuickAction(
    @DrawableRes icon: Int,
    label: Int,
    onClick: () -> Unit,
) {
    val text = stringResource(label)
    Column(
        modifier = Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        QuickActionButton(icon = icon, contentDescription = text, onClick = onClick)
        Spacer(Modifier.height(4.dp))
        Text(
            // The button already announces the label
            modifier = Modifier.clearAndSetSemantics {},
            text = text,
            style = UI.typo.c.style(color = UI.colors.gray, textAlign = TextAlign.Center),
            maxLines = LabelMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A 40 dp filled circle inside a 48 dp click target (the ripple covers the target). */
@Composable
private fun QuickActionButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minimumTouchTarget()
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(ButtonSize)
                .clip(CircleShape)
                .background(UI.colors.medium),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = UI.colors.pureInverse,
            )
        }
    }
}
