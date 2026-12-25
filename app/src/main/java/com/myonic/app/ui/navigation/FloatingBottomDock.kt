package com.myonic.app.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myonic.app.R
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class BottomTab(
    val route: MyonicRoute,
    @param:StringRes val labelRes: Int,
    @param:DrawableRes val iconRes: Int,
    @param:DrawableRes val activeIconRes: Int,
) {
    SCHEDULE(
        route = MyonicRoute.Schedule,
        labelRes = R.string.nav_schedule,
        iconRes = R.drawable.ic_nav_calendar,
        activeIconRes = R.drawable.ic_nav_calendar_filled,
    ),
    PROGRESS(
        route = MyonicRoute.Progress,
        labelRes = R.string.nav_progress,
        iconRes = R.drawable.ic_nav_progress,
        activeIconRes = R.drawable.ic_nav_progress,
    ),
    PROGRAMS(
        route = MyonicRoute.Programs,
        labelRes = R.string.nav_programs,
        iconRes = R.drawable.ic_dumbbell,
        activeIconRes = R.drawable.ic_dumbbell,
    ),
    PROFILE(
        route = MyonicRoute.Profile,
        labelRes = R.string.nav_profile,
        iconRes = R.drawable.ic_nav_profile_outlined,
        activeIconRes = R.drawable.ic_nav_profile,
    ),
}

@Composable
fun FloatingBottomDock(
    selectedTab: BottomTab,
    onTabSelected: (BottomTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tabs = BottomTab.entries
    val tabCount = tabs.size
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val indicatorPos = remember { Animatable(selectedTab.ordinal.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var hoveredIdx by remember { mutableIntStateOf(selectedTab.ordinal) }

    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)

    val pillSpring = remember {
        spring<Float>(
            dampingRatio = 0.80f,
            stiffness = 420f,
        )
    }

    LaunchedEffect(selectedTab) {
        if (!isDragging) {
            hoveredIdx = selectedTab.ordinal
            indicatorPos.animateTo(selectedTab.ordinal.toFloat(), pillSpring)
        }
    }

    val visualTab = if (isDragging) tabs[hoveredIdx.coerceIn(0, tabCount - 1)] else selectedTab
    val indicatorFill = MaterialTheme.colorScheme.primaryContainer.copy(
        alpha = if (isDragging) 0.82f else 0.72f
    )
    val indicatorBorder = MaterialTheme.colorScheme.primary.copy(
        alpha = if (isDragging) 0.85f else 0.55f
    )
    val pillShape = remember { RoundedCornerShape(22.dp) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .pointerInput(tabCount) {
                    fun updateFromX(xPx: Float) {
                        val stepPx = size.width / tabCount.toFloat()
                        if (stepPx <= 0f) return
                        val rawPos = ((xPx / stepPx) - 0.5f)
                            .coerceIn(0f, (tabCount - 1).toFloat())
                        scope.launch { indicatorPos.snapTo(rawPos) }
                        val nearest = rawPos.roundToInt().coerceIn(0, tabCount - 1)
                        if (nearest != hoveredIdx) {
                            hoveredIdx = nearest
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }

                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            hoveredIdx = currentSelectedTab.ordinal
                            updateFromX(offset.x)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            updateFromX(change.position.x)
                        },
                        onDragEnd = {
                            val target = hoveredIdx.coerceIn(0, tabCount - 1)
                            if (tabs[target] != currentSelectedTab) {
                                currentOnTabSelected(tabs[target])
                            }
                            isDragging = false
                            scope.launch {
                                indicatorPos.animateTo(target.toFloat(), pillSpring)
                            }
                        },
                        onDragCancel = {
                            val reset = currentSelectedTab.ordinal
                            hoveredIdx = reset
                            isDragging = false
                            scope.launch {
                                indicatorPos.animateTo(reset.toFloat(), pillSpring)
                            }
                        },
                    )
                },
        ) {
            val tabWidth = maxWidth / tabCount
            val pillWidth = (tabWidth - 4.dp).coerceAtLeast(48.dp)
            val constraintsScope = this

            // indicatorPos.value is read strictly inside layout/draw lambdas (zero recompositions during drag or glide)
            Box(
                modifier = Modifier
                    .offset {
                        val stepPx = constraintsScope.constraints.maxWidth / tabCount.toFloat()
                        val sideGapPx = (stepPx - pillWidth.toPx()) / 2f
                        IntOffset(
                            x = (indicatorPos.value * stepPx + sideGapPx).roundToInt(),
                            y = 0,
                        )
                    }
                    .width(pillWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val pos = indicatorPos.value
                        val stretch = (abs(pos - pos.roundToInt()) * 2f).coerceIn(0f, 1f)
                        val grabLift = if (isDragging) 1.05f else 1f
                        scaleX = grabLift + 0.08f * stretch
                        scaleY = grabLift - 0.03f * stretch
                    }
                    .clip(pillShape)
                    .background(indicatorFill)
                    .border(width = 1.25.dp, color = indicatorBorder, shape = pillShape),
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val selected = tab == visualTab
                    val tabLabel = stringResource(tab.labelRes)
                    val tint by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(150),
                        label = "tabTint",
                    )
                    val interaction = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pillShape)
                            .selectable(
                                selected = selected,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    if (tab != selectedTab) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onTabSelected(tab)
                                    }
                                },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(if (selected) tab.activeIconRes else tab.iconRes),
                            contentDescription = tabLabel,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = tabLabel,
                            color = tint,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
