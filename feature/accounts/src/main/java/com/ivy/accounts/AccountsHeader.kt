package com.ivy.accounts

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivy.creditcards.session.AccountsSegment
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.legacy.utils.clickableNoIndication
import com.ivy.legacy.utils.rememberInteractionSource
import com.ivy.ui.R
import com.ivy.wallet.ui.theme.Red
import com.ivy.wallet.ui.theme.White
import com.ivy.wallet.ui.theme.components.CircleButtonFilled
import com.ivy.wallet.ui.theme.components.IvyIcon

// 48 dp side buttons (24 dp icon + 12 dp click padding each side) in a 56 dp toolbar; the icon
// centres and the pill width are the same as with the earlier 40 dp buttons
private val ToolbarHorizontalPadding = 12.dp
private val PillHeight = 40.dp
private val PillPadding = 4.dp
private val SideButtonSpace = 48.dp
private val SideButtonGap = 4.dp
private val ToolbarVerticalPadding = 4.dp
private val ToolbarIconClickPadding = 12.dp
private val BadgeSize = 16.dp
private val BadgeHorizontalPadding = 4.dp

// The badge hangs off the label's top-right corner, just touching the last letter
private val BadgeOverhangX = 14.dp
private val BadgeOverhangY = 6.dp
private const val ThumbFraction = 0.5f
private val CaptionLetterSpacing = 2.sp
private const val ChevronOpenRotation = 180f

/**
 * CRED-style sticky toolbar: [reorder] [ ACCOUNTS | CREDIT CARDS (badge) ] [settings].
 * The reorder button is only shown when the current segment supports reordering.
 */
@Composable
fun AccountsHeaderToolbar(
    segment: AccountsSegment,
    showReorder: Boolean,
    dueCardsCount: Int,
    onSegmentSelect: (AccountsSegment) -> Unit,
    onReorderClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ToolbarHorizontalPadding, vertical = ToolbarVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(SideButtonSpace), contentAlignment = Alignment.CenterStart) {
            if (showReorder) {
                ToolbarIcon(
                    modifier = Modifier.testTag("reorder_button"),
                    icon = R.drawable.ic_reorder,
                    contentDescription = stringResource(R.string.reorder),
                    onClick = onReorderClick,
                )
            }
        }
        Spacer(Modifier.width(SideButtonGap))
        SegmentPillToggle(
            modifier = Modifier.weight(1f),
            segment = segment,
            dueCardsCount = dueCardsCount,
            onSegmentSelect = onSegmentSelect,
        )
        Spacer(Modifier.width(SideButtonGap))
        Box(modifier = Modifier.width(SideButtonSpace), contentAlignment = Alignment.CenterEnd) {
            ToolbarIcon(
                modifier = Modifier.testTag("settings_button"),
                icon = R.drawable.ic_settings,
                contentDescription = stringResource(R.string.settings),
                onClick = onSettingsClick,
            )
        }
    }
}

/** A bare, compact toolbar icon (no filled circle), CRED style; the ripple stays circular. */
@Composable
private fun ToolbarIcon(
    icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CircleButtonFilled(
        modifier = modifier,
        icon = icon,
        contentDescription = contentDescription,
        backgroundColor = Color.Transparent,
        tint = UI.colors.pureInverse,
        clickAreaPadding = ToolbarIconClickPadding,
        onClick = onClick,
    )
}

@Composable
private fun SegmentPillToggle(
    segment: AccountsSegment,
    dueCardsCount: Int,
    onSegmentSelect: (AccountsSegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 0 = thumb under ACCOUNTS, 1 = under CREDIT CARDS; read in the layer so the toggle never recomposes
    val thumbPosition = animateFloatAsState(
        targetValue = if (segment == AccountsSegment.CREDIT_CARDS) 1f else 0f,
        label = "segment_thumb",
    )
    Box(
        modifier = modifier
            // The labels set the height (large fonts grow the pill), never less than PillHeight
            .heightIn(min = PillHeight)
            .height(IntrinsicSize.Min)
            .clip(UI.shapes.rFull)
            .background(UI.colors.medium)
            .padding(PillPadding)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction = ThumbFraction)
                .fillMaxHeight()
                .graphicsLayer { translationX = size.width * thumbPosition.value }
                .clip(UI.shapes.rFull)
                .background(UI.colors.pure)
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            SegmentLabel(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.segment_accounts),
                selected = segment == AccountsSegment.ACCOUNTS,
                onClick = { onSegmentSelect(AccountsSegment.ACCOUNTS) },
            )
            SegmentLabel(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.segment_credit_cards),
                selected = segment == AccountsSegment.CREDIT_CARDS,
                onClick = { onSegmentSelect(AccountsSegment.CREDIT_CARDS) },
                badgeCount = dueCardsCount,
            )
        }
    }
}

@Composable
private fun SegmentLabel(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
) {
    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(UI.shapes.rFull)
            .clickableNoIndication(rememberInteractionSource(), onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The badge hangs off the label's corner instead of taking label width, so the label keeps
        // its full width at large font sizes; a label that still does not fit ends in an ellipsis
        BadgedLabel(
            modifier = Modifier.weight(1f, fill = false),
            badgeCount = badgeCount,
        ) {
            Text(
                text = text.uppercase(),
                style = UI.typo.c.style(
                    color = if (selected) UI.colors.pureInverse else UI.colors.gray,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                ).copy(letterSpacing = 1.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * [label] with the count badge hanging off its top-right corner. The badge is placed outside
 * the label when there is room and pulled in over the last letters when there is not, so it is
 * never clipped by the pill.
 */
@Composable
private fun BadgedLabel(
    badgeCount: Int,
    modifier: Modifier = Modifier,
    label: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(label, { if (badgeCount > 0) CountBadge(count = badgeCount) }),
        modifier = modifier,
    ) { (labelMeasurables, badgeMeasurables), constraints ->
        val labelPlaceable = labelMeasurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val badgePlaceable = badgeMeasurables.firstOrNull()?.measure(Constraints())
        val overhangX = BadgeOverhangX.roundToPx()
        val width = if (badgePlaceable == null) {
            labelPlaceable.width
        } else {
            (labelPlaceable.width + overhangX).coerceAtMost(constraints.maxWidth)
        }
        layout(width, labelPlaceable.height) {
            labelPlaceable.place(0, 0)
            badgePlaceable?.place(x = width - badgePlaceable.width, y = -BadgeOverhangY.roundToPx())
        }
    }
}

@Composable
private fun CountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            // A circle for one digit, a pill for two
            .defaultMinSize(minWidth = BadgeSize, minHeight = BadgeSize)
            .clip(UI.shapes.rFull)
            .background(Red)
            .padding(horizontal = BadgeHorizontalPadding)
            .testTag("due_badge"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            style = UI.typo.c.style(color = White, fontWeight = FontWeight.Bold).copy(fontSize = 9.sp),
            maxLines = 1,
        )
    }
}

/**
 * Centred caption ("TOTAL BALANCE" / "STATEMENT DUE FOR 3 CARDS") with the big amount
 * (currency symbol + number), an optional secondary line, and, when [onDrawerToggle] is
 * given, a chevron that opens the breakdown drawer.
 */
@Composable
fun AccountsHeaderSummary(
    caption: String,
    currencySymbol: String,
    amountText: String,
    modifier: Modifier = Modifier,
    secondaryLine: String? = null,
    drawerExpanded: Boolean = false,
    onDrawerToggle: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = caption.uppercase(),
            style = UI.typo.c.style(
                color = UI.colors.gray,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ).copy(letterSpacing = CaptionLetterSpacing),
        )
        Spacer(Modifier.height(4.dp))
        AmountRow(
            currencySymbol = currencySymbol,
            amountText = amountText,
            drawerExpanded = drawerExpanded,
            onDrawerToggle = onDrawerToggle,
        )
        if (secondaryLine != null && !drawerExpanded) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = secondaryLine,
                style = UI.typo.c.style(color = UI.colors.gray, fontWeight = FontWeight.Medium),
            )
        }
    }
}

@Composable
private fun AmountRow(
    currencySymbol: String,
    amountText: String,
    drawerExpanded: Boolean,
    onDrawerToggle: (() -> Unit)?,
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (drawerExpanded) ChevronOpenRotation else 0f,
        label = "breakdown_chevron",
    )
    Row(
        modifier = Modifier
            .clip(UI.shapes.rFull)
            .then(
                if (onDrawerToggle != null) {
                    Modifier.clickableNoIndication(rememberInteractionSource(), onDrawerToggle)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            modifier = Modifier
                .padding(bottom = 6.dp)
                .testTag("header_currency_symbol"),
            text = currencySymbol,
            style = UI.typo.nB1.style(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.width(2.dp))
        Text(
            modifier = Modifier.testTag("header_amount"),
            text = amountText,
            style = UI.typo.nH2.style(fontWeight = FontWeight.ExtraBold),
        )
        if (onDrawerToggle != null) {
            Spacer(Modifier.width(4.dp))
            IvyIcon(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .rotate(chevronRotation),
                icon = R.drawable.ic_expand_more,
                tint = UI.colors.gray,
                contentDescription = stringResource(
                    if (drawerExpanded) R.string.hide_breakdown else R.string.show_breakdown
                ),
            )
        }
    }
}
