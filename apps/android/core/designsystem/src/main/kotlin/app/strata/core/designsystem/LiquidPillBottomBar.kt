package app.strata.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun LiquidPillBottomBar(
    selectedTab: StrataNavTab,
    labels: Map<StrataNavTab, String>,
    onTabSelected: (StrataNavTab) -> Unit,
    onQuickAddClick: () -> Unit,
    quickAddContentDescription: String,
    modifier: Modifier = Modifier,
    quickAddModifier: Modifier = Modifier,
    capitalTabModifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    val haptics = rememberStrataHaptics()
    val slotIndex =
        when (selectedTab) {
            StrataNavTab.OVERVIEW -> 0
            StrataNavTab.OPERATIONS -> 1
            StrataNavTab.CAPITAL -> 3
            StrataNavTab.PLANS -> 4
        }

    Box(
        modifier =
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(999.dp),
            color = colors.bgSurface.copy(alpha = 0.98f),
            border = BorderStroke(1.dp, colors.frostedBorder),
            tonalElevation = 0.dp,
            shadowElevation = if (colors.isDark) 0.dp else 4.dp
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val slotWidth = maxWidth / 5f
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * slotIndex,
                    animationSpec =
                    spring(
                        stiffness = Spring.StiffnessMediumLow,
                        dampingRatio = 0.88f
                    ),
                    label = "liquid_nav_offset"
                )

                Box(
                    modifier =
                    Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colors.accentBrand.copy(alpha = if (colors.isDark) 0.18f else 0.14f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    NavBarTabItem(
                        tab = StrataNavTab.OVERVIEW,
                        label = labels[StrataNavTab.OVERVIEW].orEmpty(),
                        selected = selectedTab == StrataNavTab.OVERVIEW,
                        onClick = {
                            if (selectedTab != StrataNavTab.OVERVIEW) {
                                haptics.perform(StrataHapticType.TAB_SWITCH)
                                onTabSelected(StrataNavTab.OVERVIEW)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    NavBarTabItem(
                        tab = StrataNavTab.OPERATIONS,
                        label = labels[StrataNavTab.OPERATIONS].orEmpty(),
                        selected = selectedTab == StrataNavTab.OPERATIONS,
                        onClick = {
                            if (selectedTab != StrataNavTab.OPERATIONS) {
                                haptics.perform(StrataHapticType.TAB_SWITCH)
                                onTabSelected(StrataNavTab.OPERATIONS)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier =
                            quickAddModifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(colors.accentBrand, colors.accentSecondary)
                                    )
                                ).clickable {
                                    haptics.perform(StrataHapticType.KEYPAD_TAP)
                                    onQuickAddClick()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = quickAddContentDescription,
                                tint = colors.textOnAccent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    NavBarTabItem(
                        tab = StrataNavTab.CAPITAL,
                        label = labels[StrataNavTab.CAPITAL].orEmpty(),
                        selected = selectedTab == StrataNavTab.CAPITAL,
                        onClick = {
                            if (selectedTab != StrataNavTab.CAPITAL) {
                                haptics.perform(StrataHapticType.TAB_SWITCH)
                                onTabSelected(StrataNavTab.CAPITAL)
                            }
                        },
                        modifier = Modifier.weight(1f).then(capitalTabModifier)
                    )
                    NavBarTabItem(
                        tab = StrataNavTab.PLANS,
                        label = labels[StrataNavTab.PLANS].orEmpty(),
                        selected = selectedTab == StrataNavTab.PLANS,
                        onClick = {
                            if (selectedTab != StrataNavTab.PLANS) {
                                haptics.perform(StrataHapticType.TAB_SWITCH)
                                onTabSelected(StrataNavTab.PLANS)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun NavBarTabItem(
    tab: StrataNavTab,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = StrataTheme.colors
    val tint by animateColorAsState(
        targetValue = if (selected) colors.accentBrand else colors.textMuted,
        label = "nav_tab_tint"
    )
    Column(
        modifier =
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
