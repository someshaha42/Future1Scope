package com.example.framescope.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.framescope.capability.OptionSupportInfo
import com.example.framescope.ui.theme.FrameScopeColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SupportStatusPill(
    isSupported: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val bgColor = if (isSupported) FrameScopeColors.ReadyGreenBg else FrameScopeColors.SpecRedContainer
    val borderColor = if (isSupported) {
        FrameScopeColors.ReadyGreen.copy(alpha = 0.45f)
    } else {
        FrameScopeColors.SpecRedBorder
    }
    val textColor = if (isSupported) FrameScopeColors.ReadyGreen else FrameScopeColors.SpecRedText
    val label = when {
        compact && isSupported -> "✓"
        compact && !isSupported -> "✕"
        isSupported -> "✓ Supported"
        else -> "✕ Unsupported"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = if (compact) 10.sp else 11.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 10.dp,
                vertical = if (compact) 1.5.dp else 3.5.dp
            )
        )
    }
}

@Composable
fun AlternativeInUseBanner(
    alternativeName: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(FrameScopeColors.ReadyGreen.copy(alpha = 0.65f))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Alternative in use",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = FrameScopeColors.ReadyGreen,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = alternativeName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = if (compact) 12.sp else 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = FrameScopeColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = FrameScopeColors.ReadyGreenBg,
                    border = BorderStroke(1.dp, FrameScopeColors.ReadyGreen.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "✓ Active",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = if (compact) 9.5.sp else 10.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = FrameScopeColors.ReadyGreen,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    NeumorphicGlassCard(
        modifier = modifier,
        cornerRadius = if (compact) 18.dp else 22.dp,
        elevation = if (compact) 5.dp else 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 11.dp else 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = if (compact) {
                        MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    },
                    color = FrameScopeColors.TextPrimary
                )
                trailing?.invoke()
            }
            Spacer(modifier = Modifier.height(if (compact) 7.dp else 12.dp))
            content()
        }
    }
}

@Composable
fun SelectableOptionCard(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    supportInfo: OptionSupportInfo? = null
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) FrameScopeColors.SelectionBlue else FrameScopeColors.GlassRimTop,
        label = "option_border"
    )
    val containerTop by animateColorAsState(
        targetValue = if (selected) {
            FrameScopeColors.SelectionBlueTint.copy(alpha = 0.28f)
        } else {
            FrameScopeColors.GlassFillTop
        },
        label = "option_bg_top"
    )
    val containerBottom by animateColorAsState(
        targetValue = if (selected) {
            FrameScopeColors.SelectionBlueTint.copy(alpha = 0.14f)
        } else {
            FrameScopeColors.InnerSurface
        },
        label = "option_bg_bottom"
    )

    val shape = RoundedCornerShape(18.dp)
    val lightShadow = FrameScopeColors.NeuShadowLight
    val darkShadow = FrameScopeColors.NeuShadowDark

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .neumorphicShadow(
                cornerRadius = 18.dp,
                elevation = if (selected) 5.dp else 4.dp,
                lightColor = lightShadow,
                darkColor = darkShadow
            )
            .clip(shape)
            .background(
                brush = Brush.linearGradient(colors = listOf(containerTop, containerBottom))
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        borderColor,
                        if (selected) borderColor.copy(alpha = 0.45f) else FrameScopeColors.GlassRimBottom
                    )
                ),
                shape = shape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) 10.dp else 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 30.dp else 36.dp)
                        .clip(RoundedCornerShape(if (compact) 9.dp else 11.dp))
                        .background(
                            brush = if (selected) {
                                Brush.linearGradient(
                                    listOf(
                                        FrameScopeColors.SelectionBlueLight,
                                        FrameScopeColors.SelectionBlue
                                    )
                                )
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        FrameScopeColors.GlassFillTop,
                                        FrameScopeColors.ElevatedSurface
                                    )
                                )
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) Color.White.copy(alpha = 0.4f) else FrameScopeColors.GlassRimTop,
                            shape = RoundedCornerShape(if (compact) 9.dp else 11.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (selected) Color.White else FrameScopeColors.TextSecondary,
                        modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (supportInfo != null) {
                        SupportStatusPill(
                            isSupported = supportInfo.isSupported,
                            compact = true
                        )
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .size(if (compact) 8.dp else 9.dp)
                                .clip(CircleShape)
                                .background(FrameScopeColors.SelectionBlue)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (compact) 7.dp else 12.dp))

            Text(
                text = title,
                style = if (compact) {
                    MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                },
                color = FrameScopeColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(if (compact) 2.dp else 3.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = if (compact) 11.sp else 12.sp,
                        lineHeight = if (compact) 14.sp else 16.sp
                    ),
                    color = FrameScopeColors.TextSecondary
                )
            }

            if (supportInfo != null) {
                Spacer(modifier = Modifier.height(6.dp))
                SupportStatusPill(isSupported = supportInfo.isSupported)
                if (!supportInfo.isSupported && !supportInfo.alternativeName.isNullOrBlank()) {
                    AlternativeInUseBanner(
                        alternativeName = supportInfo.alternativeName,
                        compact = true
                    )
                }
            }
        }
    }
}

/**
 * Floating pure-text read-only info overlay container:
 * - Renders bold floating text directly over the screen with no box background, border, icons, or dividers.
 * - Taps pass straight through to any underlying buttons (including the toggle icon itself).
 * - Vertical drag gestures starting inside the floating text bounds scroll smoothly without clicking underneath.
 */
@Composable
fun FloatingPassThroughInfoContainer(
    visible: Boolean,
    overlayTestTag: String,
    modifier: Modifier = Modifier,
    overlayPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 72.dp),
    overlayAlignment: Alignment = Alignment.Center,
    maxOverlayHeightFraction: Float = 0.68f,
    onDismiss: () -> Unit = {},
    infoContent: @Composable ColumnScope.() -> Unit,
    screenContent: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val latestVisible by rememberUpdatedState(visible)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    var containerCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var overlayCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var scrollOffsetPx by remember { mutableFloatStateOf(0f) }
    var maxScrollPx by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var contentHeightPx by remember { mutableFloatStateOf(0f) }
    var flingJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(visible) {
        if (!visible) {
            flingJob?.cancel()
            scrollOffsetPx = 0f
            overlayCoords = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { containerCoords = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!latestVisible) return@awaitEachGesture

                    val oCoords = overlayCoords
                    val cCoords = containerCoords
                    if (oCoords == null || cCoords == null || !oCoords.isAttached || !cCoords.isAttached) {
                        return@awaitEachGesture
                    }
                    val topLeft = cCoords.localPositionOf(oCoords, Offset.Zero)
                    val overlayRect = Rect(
                        offset = topLeft,
                        size = Size(oCoords.size.width.toFloat(), oCoords.size.height.toFloat())
                    )
                    val touchSlop = viewConfiguration.touchSlop
                    if (!overlayRect.contains(down.position)) {
                        var totalMoved = 0f
                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (!change.pressed) {
                                if (totalMoved <= touchSlop) {
                                    change.consume()
                                    latestOnDismiss()
                                }
                                break
                            }
                            totalMoved += change.positionChange().getDistance()
                        }
                        return@awaitEachGesture
                    }

                    // Do NOT consume down: taps inside text pass cleanly to underlying buttons.
                    var totalDx = 0f
                    var totalDy = 0f
                    var isDraggingOverlay = false
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                            ?: break

                        if (!change.pressed) {
                            if (isDraggingOverlay) {
                                change.consume()
                                val velY = velocityTracker.calculateVelocity().y
                                val currentMax = maxScrollPx
                                if (abs(velY) > 140f && currentMax > 0f) {
                                    flingJob?.cancel()
                                    val startVal = scrollOffsetPx.coerceIn(0f, currentMax)
                                    flingJob = coroutineScope.launch {
                                        val anim = Animatable(startVal).apply {
                                            updateBounds(0f, currentMax)
                                        }
                                        val decay = splineBasedDecay<Float>(density)
                                        anim.animateDecay(-velY, decay) {
                                            scrollOffsetPx = value.coerceIn(0f, currentMax)
                                        }
                                    }
                                }
                            }
                            break
                        }

                        val delta = change.positionChange()
                        if (delta != Offset.Zero) {
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            totalDx += delta.x
                            totalDy += delta.y
                            if (!isDraggingOverlay &&
                                abs(totalDy) > touchSlop &&
                                abs(totalDy) > abs(totalDx) &&
                                maxScrollPx > 0f
                            ) {
                                isDraggingOverlay = true
                                flingJob?.cancel()
                            }
                            if (isDraggingOverlay) {
                                change.consume()
                                scrollOffsetPx = (scrollOffsetPx - delta.y).coerceIn(0f, maxScrollPx)
                            }
                        }
                    }
                }
            }
    ) {
        screenContent()

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(initialScale = 0.97f),
            exit = fadeOut() + scaleOut(targetScale = 0.97f),
            modifier = Modifier
                .align(overlayAlignment)
                .padding(overlayPadding)
        ) {
            val containerH = containerCoords?.size?.height ?: 0
            val maxOverlayHeightDp = if (containerH > 0) {
                with(density) { (containerH * maxOverlayHeightFraction).toDp().coerceIn(200.dp, 580.dp) }
            } else {
                460.dp
            }

            // Pure bold text layer: zero backgrounds, borders, icons, or pointer modifiers.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxOverlayHeightDp)
                    .onGloballyPositioned { overlayCoords = it }
                    .testTag(overlayTestTag)
            ) {
                Layout(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = if (maxScrollPx > 1f) 8.dp else 0.dp)
                        .clipToBounds(),
                    content = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            content = infoContent
                        )
                    }
                ) { measurables, constraints ->
                    val childMaxW = constraints.maxWidth
                    val placeable = measurables.first().measure(
                        Constraints(
                            minWidth = childMaxW,
                            maxWidth = childMaxW,
                            minHeight = 0,
                            maxHeight = Constraints.Infinity
                        )
                    )
                    val viewportH = if (constraints.hasBoundedHeight) {
                        placeable.height.coerceAtMost(constraints.maxHeight)
                    } else {
                        placeable.height
                    }
                    val nextMaxScroll = (placeable.height - viewportH).coerceAtLeast(0).toFloat()
                    if (maxScrollPx != nextMaxScroll) {
                        maxScrollPx = nextMaxScroll
                    }
                    if (viewportHeightPx != viewportH.toFloat()) {
                        viewportHeightPx = viewportH.toFloat()
                    }
                    if (contentHeightPx != placeable.height.toFloat()) {
                        contentHeightPx = placeable.height.toFloat()
                    }
                    if (scrollOffsetPx > nextMaxScroll) {
                        scrollOffsetPx = nextMaxScroll
                    }
                    val drawOffsetY = -scrollOffsetPx.roundToInt().coerceIn(0, nextMaxScroll.roundToInt())
                    layout(childMaxW, viewportH) {
                        placeable.placeRelative(0, drawOffsetY)
                    }
                }

                if (maxScrollPx > 1f && viewportHeightPx > 0f && contentHeightPx > viewportHeightPx) {
                    val trackH = viewportHeightPx
                    val thumbH = ((viewportHeightPx / contentHeightPx) * trackH).coerceIn(24f, trackH * 0.7f)
                    val scrollFrac = (scrollOffsetPx / maxScrollPx).coerceIn(0f, 1f)
                    val thumbOffsetY = ((trackH - thumbH) * scrollFrac).roundToInt()

                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset { IntOffset(0, thumbOffsetY) }
                            .width(3.dp)
                            .height(with(density) { thumbH.toDp() })
                            .clip(RoundedCornerShape(50))
                            .background(FrameScopeColors.SelectionBlue.copy(alpha = 0.65f))
                    )
                }
            }
        }
    }
}

@Composable
fun FloatingInfoItemRow(
    label: String,
    value: String,
    statusPositive: Boolean? = null
) {
    val isDark = FrameScopeColors.IsDark
    val haloShadow = androidx.compose.ui.graphics.Shadow(
        color = if (isDark) Color(0xF0000000) else Color(0xFAFFFFFF),
        offset = Offset.Zero,
        blurRadius = 12f
    )
    val labelColor = if (isDark) Color(0xFFD6E4FF) else Color(0xFF1E3A8A)
    val valueColor = when (statusPositive) {
        true -> if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
        false -> if (isDark) Color(0xFFFB7185) else Color(0xFFB91C1C)
        null -> if (isDark) Color.White else Color(0xFF0A0F1A)
    }

    val lineText = androidx.compose.ui.text.buildAnnotatedString {
        if (label.isNotBlank()) {
            pushStyle(
                androidx.compose.ui.text.SpanStyle(
                    color = labelColor,
                    fontWeight = FontWeight.Bold
                )
            )
            append("$label: ")
            pop()
        }
        pushStyle(
            androidx.compose.ui.text.SpanStyle(
                color = valueColor,
                fontWeight = FontWeight.ExtraBold
            )
        )
        append(value)
        pop()
    }

    Text(
        text = lineText,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontFamily = com.example.framescope.ui.theme.OutfitFontFamily,
            fontFeatureSettings = "tnum",
            fontSize = 15.5.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Bold,
            shadow = haloShadow
        ),
        modifier = Modifier.fillMaxWidth()
    )
}


