package com.example.framescope.ui.crop

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.framescope.crop.TimelineSegment
import com.example.framescope.ui.components.NeumorphicGlassCard
import com.example.framescope.ui.theme.FrameScopeColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class TimelineTouchMode {
    SCRUB_OR_TAP,
    TRIM_LEFT_HANDLE,
    TRIM_RIGHT_HANDLE,
    PINCH_ZOOM
}

private data class SplitGapSelection(
    val leftSegId: String,
    val rightSegId: String,
    val anchorX: Float
)

@Composable
internal fun CropTimelineBar(
    sourceDurationMs: Long,
    totalTimelineDurationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPositionMs: Long,
    mainSegments: List<TimelineSegment>,
    mainThumbnails: List<Bitmap>,
    selectedSegmentId: String?,
    timelineZoomDpPerSec: Float,
    onScrubStart: () -> Unit,
    onScrubTo: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    onSeek: (Long, Boolean) -> Unit,
    onTrimRangeChanged: (Long, Long) -> Unit,
    onUpdateSegmentBounds: (String, Long, Long, Long) -> Unit,
    onEndSegmentTrim: () -> Unit,
    onTimelineZoomChanged: (Float) -> Unit,
    onSelectSegment: (String) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDeleteSegment: (String) -> Unit,
    onDeleteSelected: () -> Unit,
    onMergeSegments: (String, String) -> Unit
) {
    val safeSourceDur = sourceDurationMs.coerceAtLeast(1L)
    val safeTotalDur = totalTimelineDurationMs.coerceAtLeast(1L)
    val safeStart = trimStartMs.coerceIn(0L, safeSourceDur)
    val safeEnd = trimEndMs.coerceIn(safeStart, safeSourceDur).let {
        if (it <= safeStart && safeSourceDur > 0L) safeSourceDur else it
    }
    val safePos = currentPositionMs.coerceIn(0L, safeTotalDur)

    var editingBound by remember { mutableStateOf<TrimTimeBound?>(null) }
    var openGapMenu by remember { mutableStateOf<SplitGapSelection?>(null) }

    editingBound?.let { bound ->
        TrimTimeInputDialog(
            bound = bound,
            durationMs = safeSourceDur,
            currentStartMs = safeStart,
            currentEndMs = safeEnd,
            onDismiss = { editingBound = null },
            onConfirmMs = { enteredMs ->
                val minSpan = minOf(500L, safeSourceDur)
                if (bound == TrimTimeBound.START) {
                    val nextStart = enteredMs.coerceIn(0L, (safeEnd - minSpan).coerceAtLeast(0L))
                    onTrimRangeChanged(nextStart, safeEnd)
                    onSeek(0L, false)
                } else {
                    val nextEnd = enteredMs.coerceIn((safeStart + minSpan).coerceAtMost(safeSourceDur), safeSourceDur)
                    onTrimRangeChanged(safeStart, nextEnd)
                    onSeek(safeTotalDur, false)
                }
                editingBound = null
            }
        )
    }

    val thumbImages: List<ImageBitmap> = remember(mainThumbnails) {
        mainThumbnails.mapNotNull { bmp ->
            if (!bmp.isRecycled) runCatching { bmp.asImageBitmap() }.getOrNull() else null
        }
    }

    val density = LocalDensity.current
    val minZoomDpPerSec = remember(safeSourceDur) {
        val durSec = (safeSourceDur / 1_000f).coerceAtLeast(1f)
        (260f / durSec).coerceIn(2f, 14f)
    }
    val maxZoomDpPerSec = 240f
    val clampedZoomDp = timelineZoomDpPerSec.coerceIn(minZoomDpPerSec, maxZoomDpPerSec)
    val pxPerSec = with(density) { clampedZoomDp.dp.toPx() }.coerceAtLeast(4f)
    val pxPerMs = (pxPerSec / 1_000f).coerceAtLeast(0.002f)

    val handleHitPx = with(density) { 24.dp.toPx() }
    val seamHitPx = with(density) { 16.dp.toPx() }
    val tapSlopPx = with(density) { 8.dp.toPx() }

    val latestPos by rememberUpdatedState(safePos)
    val latestTotalDur by rememberUpdatedState(safeTotalDur)
    val latestSourceDur by rememberUpdatedState(safeSourceDur)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestZoomDp by rememberUpdatedState(clampedZoomDp)
    val latestMinZoomDp by rememberUpdatedState(minZoomDpPerSec)
    val latestSegments by rememberUpdatedState(mainSegments)
    val latestSelectedSegId by rememberUpdatedState(selectedSegmentId)

    val zoomMultiplier = (clampedZoomDp / 38f).coerceIn(0.05f, 6.5f)

    NeumorphicGlassCard(
        modifier = Modifier.testTag("crop_video_timeline_card"),
        cornerRadius = 18.dp,
        elevation = 5.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Start pill | Playhead / Total + Zoom badge | End pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = FrameScopeColors.InnerSurface,
                    border = BorderStroke(1.dp, FrameScopeColors.SelectionBlue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { editingBound = TrimTimeBound.START }
                        .testTag("trim_start_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Start ${formatTimelineMs(safeStart)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Default,
                                fontFeatureSettings = "tnum",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = FrameScopeColors.TextPrimary
                        )
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit start time",
                            tint = FrameScopeColors.SelectionBlue,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${formatTimelineMs(safePos)} / ${formatTimelineMs(safeTotalDur)}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Default,
                            fontFeatureSettings = "tnum",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = FrameScopeColors.SelectionBlue
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = FrameScopeColors.SelectionBlueTint,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                val nextDp = if (clampedZoomDp < 60f) 76f else 38f
                                onTimelineZoomChanged(nextDp.coerceIn(minZoomDpPerSec, maxZoomDpPerSec))
                            }
                            .testTag("timeline_zoom_badge")
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1fx", zoomMultiplier),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Default,
                                fontFeatureSettings = "tnum",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = FrameScopeColors.SelectionBlue,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = FrameScopeColors.InnerSurface,
                    border = BorderStroke(1.dp, FrameScopeColors.SelectionBlue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { editingBound = TrimTimeBound.END }
                        .testTag("trim_end_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "End ${formatTimelineMs(safeEnd)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Default,
                                fontFeatureSettings = "tnum",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = FrameScopeColors.TextPrimary
                        )
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit end time",
                            tint = FrameScopeColors.SelectionBlue,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            // Viewport-culled Canvas Filmstrip Timeline:
            // Fixed Center Playhead Needle + 2-Finger Pinch Zoom (zero Constraints overflow) +
            // Draggable Left/Right Segment Trim Handles + Split Seams + Live Scrubbing
            val selectionBlue = FrameScopeColors.SelectionBlue
            val rulerTickColor = Color.White.copy(alpha = 0.28f)
            val gapWidthPx = with(density) { 8.dp.toPx() }
            val handleWidthPx = with(density) { 11.dp.toPx() }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0A0E16))
                    .border(1.dp, FrameScopeColors.BorderSubtle, RoundedCornerShape(12.dp))
                    .clipToBounds()
                    .testTag("crop_video_timeline")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()

                            val viewportW = size.width.toFloat().coerceAtLeast(1f)
                            val centerX = viewportW * 0.5f
                            val curPxPerMs = latestPxPerMs
                            val curPos = latestPos
                            val playheadOffsetPx = centerX - curPos * curPxPerMs
                            val segs = latestSegments
                            val selSegId = latestSelectedSegId ?: segs.firstOrNull()?.id

                            // Compute segment screen intervals for hit-testing handles & taps
                            data class SegLayout(
                                val index: Int,
                                val seg: TimelineSegment,
                                val timelineStartMs: Long,
                                val leftPx: Float,
                                val rightPx: Float
                            )

                            val layouts = buildList {
                                var accMs = 0L
                                segs.forEachIndexed { idx, s ->
                                    val lPx = playheadOffsetPx + accMs * curPxPerMs +
                                        (if (idx > 0) gapWidthPx * 0.5f else 0f)
                                    val rPx = playheadOffsetPx + (accMs + s.durationMs) * curPxPerMs -
                                        (if (idx < segs.lastIndex) gapWidthPx * 0.5f else 0f)
                                    add(SegLayout(idx, s, accMs, lPx, rPx))
                                    accMs += s.durationMs
                                }
                            }

                            val selLayout = layouts.firstOrNull { it.seg.id == selSegId } ?: layouts.firstOrNull()
                            var touchMode = TimelineTouchMode.SCRUB_OR_TAP
                            if (selLayout != null) {
                                val distLeft = abs(down.position.x - selLayout.leftPx)
                                val distRight = abs(down.position.x - selLayout.rightPx)
                                when {
                                    distLeft <= handleHitPx && distLeft <= distRight -> {
                                        touchMode = TimelineTouchMode.TRIM_LEFT_HANDLE
                                    }
                                    distRight <= handleHitPx -> {
                                        touchMode = TimelineTouchMode.TRIM_RIGHT_HANDLE
                                    }
                                }
                            }

                            val trimTargetSeg = selLayout?.seg
                            val trimInitialStart = trimTargetSeg?.sourceStartMs ?: 0L
                            val trimInitialEnd = trimTargetSeg?.sourceEndMs ?: latestSourceDur
                            var trimAccDx = 0f

                            var totalMove = 0f
                            var dragPosMs = curPos.toDouble()
                            var scrubbingStarted = false

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    if (pressed.size >= 2) {
                                        // Any time 2 fingers are down, smoothly pinch-zoom timeline (never crashes!)
                                        if (touchMode == TimelineTouchMode.TRIM_LEFT_HANDLE ||
                                            touchMode == TimelineTouchMode.TRIM_RIGHT_HANDLE
                                        ) {
                                            onEndSegmentTrim()
                                        }
                                        touchMode = TimelineTouchMode.PINCH_ZOOM
                                        val zoomDelta = event.calculateZoom()
                                        if (zoomDelta.isFinite() && zoomDelta > 0.25f && zoomDelta < 4f && abs(zoomDelta - 1f) > 0.002f) {
                                            val nextDp = (latestZoomDp * zoomDelta)
                                                .coerceIn(latestMinZoomDp, maxZoomDpPerSec)
                                            onTimelineZoomChanged(nextDp)
                                        }
                                        pressed.forEach { it.consume() }
                                        continue
                                    }

                                    if (touchMode == TimelineTouchMode.PINCH_ZOOM) {
                                        pressed.forEach { it.consume() }
                                        continue
                                    }

                                    val primary = pressed.first()
                                    val delta = primary.positionChange()
                                    totalMove += abs(delta.x) + abs(delta.y)

                                    when (touchMode) {
                                        TimelineTouchMode.TRIM_LEFT_HANDLE -> {
                                            if (abs(delta.x) > 0.05f && trimTargetSeg != null) {
                                                primary.consume()
                                                trimAccDx += delta.x
                                                val deltaMs = (trimAccDx / curPxPerMs).roundToLong()
                                                val nextStart = trimInitialStart + deltaMs
                                                onUpdateSegmentBounds(
                                                    trimTargetSeg.id,
                                                    nextStart,
                                                    trimInitialEnd,
                                                    nextStart
                                                )
                                            }
                                        }

                                        TimelineTouchMode.TRIM_RIGHT_HANDLE -> {
                                            if (abs(delta.x) > 0.05f && trimTargetSeg != null) {
                                                primary.consume()
                                                trimAccDx += delta.x
                                                val deltaMs = (trimAccDx / curPxPerMs).roundToLong()
                                                val nextEnd = trimInitialEnd + deltaMs
                                                onUpdateSegmentBounds(
                                                    trimTargetSeg.id,
                                                    trimInitialStart,
                                                    nextEnd,
                                                    nextEnd
                                                )
                                            }
                                        }

                                        TimelineTouchMode.SCRUB_OR_TAP -> {
                                            if (abs(delta.x) > 0.15f) {
                                                if (!scrubbingStarted && totalMove > tapSlopPx * 0.5f) {
                                                    scrubbingStarted = true
                                                    onScrubStart()
                                                }
                                                if (scrubbingStarted) {
                                                    primary.consume()
                                                    val deltaMs = -(delta.x / latestPxPerMs)
                                                    dragPosMs = (dragPosMs + deltaMs)
                                                        .coerceIn(0.0, latestTotalDur.toDouble())
                                                    onScrubTo(dragPosMs.roundToLong())
                                                }
                                            }
                                        }

                                        TimelineTouchMode.PINCH_ZOOM -> Unit
                                    }
                                }

                                // Handle clean tap (select segment or open split seam menu)
                                if (touchMode == TimelineTouchMode.SCRUB_OR_TAP &&
                                    !scrubbingStarted &&
                                    totalMove <= tapSlopPx
                                ) {
                                    val tapX = down.position.x
                                    // First check split seams between adjacent segments
                                    var tappedGap: SplitGapSelection? = null
                                    for (i in 0 until layouts.lastIndex) {
                                        val seamCenter = (layouts[i].rightPx + layouts[i + 1].leftPx) * 0.5f
                                        if (abs(tapX - seamCenter) <= seamHitPx) {
                                            tappedGap = SplitGapSelection(
                                                leftSegId = layouts[i].seg.id,
                                                rightSegId = layouts[i + 1].seg.id,
                                                anchorX = seamCenter
                                            )
                                            break
                                        }
                                    }
                                    if (tappedGap != null) {
                                        openGapMenu = tappedGap
                                    } else {
                                        val hitSeg = layouts.firstOrNull { tapX in it.leftPx..it.rightPx }
                                        if (hitSeg != null) {
                                            onSelectSegment(hitSeg.seg.id)
                                        }
                                    }
                                }
                            } finally {
                                if (touchMode == TimelineTouchMode.TRIM_LEFT_HANDLE ||
                                    touchMode == TimelineTouchMode.TRIM_RIGHT_HANDLE
                                ) {
                                    onEndSegmentTrim()
                                } else if (scrubbingStarted) {
                                    onScrubEnd()
                                }
                            }
                        }
                    }
            ) {
                val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerX = size.width * 0.5f
                    val playheadOffsetPx = centerX - (safePos * pxPerMs)
                    val rulerH = 16.dp.toPx()
                    val trackTop = rulerH + 3.dp.toPx()
                    val trackBottom = size.height - 5.dp.toPx()
                    val trackH = (trackBottom - trackTop).coerceAtLeast(12f)

                    // 1. Time Ruler Ticks (only visible range in viewport)
                    val stepMs = when {
                        pxPerSec >= 110f -> 500L
                        pxPerSec >= 55f -> 1_000L
                        pxPerSec >= 22f -> 2_000L
                        pxPerSec >= 8f -> 5_000L
                        else -> 15_000L
                    }
                    val visibleStartMs = ((0f - playheadOffsetPx) / pxPerMs).toLong().coerceAtLeast(0L)
                    val visibleEndMs = ((size.width - playheadOffsetPx) / pxPerMs).toLong().coerceAtMost(safeTotalDur)
                    val firstTick = (visibleStartMs / stepMs) * stepMs
                    var t = firstTick
                    while (t <= visibleEndMs + stepMs) {
                        val x = playheadOffsetPx + t * pxPerMs
                        if (x in -4f..(size.width + 4f)) {
                            val isMajor = (t % (stepMs * 2L) == 0L)
                            drawLine(
                                color = rulerTickColor,
                                start = Offset(x, if (isMajor) 2.dp.toPx() else 6.dp.toPx()),
                                end = Offset(x, rulerH),
                                strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                            )
                        }
                        t += stepMs
                    }

                    // 2. Segments (viewport-culled thumbnails + borders + trim handles)
                    val selId = selectedSegmentId ?: mainSegments.firstOrNull()?.id
                    val tileWidthPx = (trackH * 1.1f).coerceAtLeast(28f)
                    var accMs = 0L

                    mainSegments.forEachIndexed { idx, seg ->
                        val segDurMs = seg.durationMs
                        val rawLeft = playheadOffsetPx + accMs * pxPerMs + (if (idx > 0) gapWidthPx * 0.5f else 0f)
                        val rawRight = playheadOffsetPx + (accMs + segDurMs) * pxPerMs - (if (idx < mainSegments.lastIndex) gapWidthPx * 0.5f else 0f)
                        val segVisualRight = maxOf(rawRight, rawLeft + 6f)
                        accMs += segDurMs

                        // Skip completely off-screen segments
                        if (segVisualRight < -24f || rawLeft > size.width + 24f) {
                            return@forEachIndexed
                        }

                        val visLeft = rawLeft.coerceIn(0f, size.width)
                        val visRight = segVisualRight.coerceIn(visLeft, size.width)
                        val visWidth = visRight - visLeft
                        val isSegSelected = seg.id == selId

                        if (visWidth > 0.5f) {
                            // Segment background
                            drawRoundRect(
                                color = Color(0xFF192234),
                                topLeft = Offset(visLeft, trackTop),
                                size = Size(visWidth, trackH),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )

                            // Clip strictly to visible slice & draw tiled thumbnails mapped to source times
                            if (thumbImages.isNotEmpty()) {
                                clipRect(visLeft, trackTop, visRight, trackBottom) {
                                    val fullSegW = (segVisualRight - rawLeft).coerceAtLeast(1f)
                                    val firstTile = floor(((visLeft - rawLeft) / tileWidthPx).toDouble()).toInt().coerceAtLeast(0)
                                    val lastTile = ceil(((visRight - rawLeft) / tileWidthPx).toDouble()).toInt().coerceAtLeast(firstTile)
                                    for (tileIdx in firstTile..lastTile) {
                                        val tileLeft = rawLeft + tileIdx * tileWidthPx
                                        val tileRight = minOf(tileLeft + tileWidthPx, segVisualRight)
                                        val tileW = (tileRight - tileLeft).coerceAtLeast(1f)
                                        val midFrac = ((tileLeft + tileW * 0.5f - rawLeft) / fullSegW).coerceIn(0f, 1f)
                                        val srcMs = seg.sourceStartMs + segDurMs * midFrac
                                        val bmpIdx = ((srcMs / safeSourceDur.toFloat()).coerceIn(0f, 1f) * (thumbImages.size - 1))
                                            .roundToInt()
                                            .coerceIn(0, thumbImages.lastIndex)
                                        val img = thumbImages[bmpIdx]
                                        drawImage(
                                            image = img,
                                            srcOffset = IntOffset.Zero,
                                            srcSize = IntSize(img.width, img.height),
                                            dstOffset = IntOffset(tileLeft.roundToInt(), trackTop.roundToInt()),
                                            dstSize = IntSize(ceil(tileW).toInt().coerceAtLeast(1), trackH.roundToInt().coerceAtLeast(1))
                                        )
                                    }
                                }
                            }

                            // Perimeter border
                            drawRoundRect(
                                color = if (isSegSelected) Color.White else Color.White.copy(alpha = 0.28f),
                                topLeft = Offset(visLeft, trackTop),
                                size = Size(visWidth, trackH),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                style = Stroke(width = if (isSegSelected) 2.2.dp.toPx() else 1.dp.toPx())
                            )
                        }

                        // Draggable Left & Right Trim Handles on selected segment
                        if (isSegSelected) {
                            if (rawLeft in -handleWidthPx..(size.width + handleWidthPx)) {
                                val hl = (rawLeft - handleWidthPx * 0.35f)
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(hl, trackTop - 1.dp.toPx()),
                                    size = Size(handleWidthPx, trackH + 2.dp.toPx()),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                                drawLine(
                                    color = Color(0xFF101622),
                                    start = Offset(hl + handleWidthPx * 0.5f, trackTop + trackH * 0.26f),
                                    end = Offset(hl + handleWidthPx * 0.5f, trackBottom - trackH * 0.26f),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                            if (segVisualRight in -handleWidthPx..(size.width + handleWidthPx)) {
                                val hr = (segVisualRight - handleWidthPx * 0.65f)
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(hr, trackTop - 1.dp.toPx()),
                                    size = Size(handleWidthPx, trackH + 2.dp.toPx()),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                )
                                drawLine(
                                    color = Color(0xFF101622),
                                    start = Offset(hr + handleWidthPx * 0.5f, trackTop + trackH * 0.26f),
                                    end = Offset(hr + handleWidthPx * 0.5f, trackBottom - trackH * 0.26f),
                                    strokeWidth = 2.dp.toPx()
                                )
                            }
                        }

                        // Visible Split Seam marker after this segment
                        if (idx < mainSegments.lastIndex) {
                            val seamX = segVisualRight + gapWidthPx * 0.5f
                            if (seamX in -12f..(size.width + 12f)) {
                                drawRoundRect(
                                    color = selectionBlue,
                                    topLeft = Offset(seamX - 3.dp.toPx(), trackTop + trackH * 0.2f),
                                    size = Size(6.dp.toPx(), trackH * 0.6f),
                                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(seamX - 1.5.dp.toPx(), trackTop + trackH * 0.3f),
                                    size = Size(3.dp.toPx(), trackH * 0.4f),
                                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                                )
                            }
                        }
                    }

                    // 3. Fixed Center Playhead Needle
                    drawLine(
                        color = Color.White,
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, size.height),
                        strokeWidth = 2.2.dp.toPx()
                    )
                    drawCircle(
                        color = selectionBlue,
                        radius = 4.5.dp.toPx(),
                        center = Offset(centerX, 5.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.dp.toPx(),
                        center = Offset(centerX, 5.dp.toPx())
                    )
                }

                // Anchored DropdownMenu when a split seam gap is tapped
                openGapMenu?.let { gap ->
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(gap.anchorX.coerceIn(0f, viewportWidthPx).roundToInt(), 20) }
                            .size(1.dp)
                    ) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { openGapMenu = null },
                            containerColor = FrameScopeColors.CardSurface
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Delete Left Part",
                                        color = FrameScopeColors.SpecRedText,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    openGapMenu = null
                                    onDeleteSegment(gap.leftSegId)
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Delete Right Part",
                                        color = FrameScopeColors.SpecRedText,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    openGapMenu = null
                                    onDeleteSegment(gap.rightSegId)
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Merge Split",
                                        color = FrameScopeColors.SelectionBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    openGapMenu = null
                                    onMergeSegments(gap.leftSegId, gap.rightSegId)
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Timeline Action Bar: ONLY Split and Delete
            val canSplit = mainSegments.isNotEmpty()
            val canDelete = mainSegments.size > 1

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimelineBarActionButton(
                    icon = Icons.Rounded.ContentCut,
                    label = "Split",
                    enabled = canSplit,
                    testTag = "timeline_split_button",
                    onClick = onSplitAtPlayhead,
                    modifier = Modifier.weight(1f)
                )
                TimelineBarActionButton(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    enabled = canDelete,
                    tintOverride = if (canDelete) FrameScopeColors.SpecRedText else null,
                    testTag = "timeline_delete_button",
                    onClick = onDeleteSelected,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TimelineBarActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tintOverride: Color? = null
) {
    val contentTint = when {
        !enabled -> FrameScopeColors.TextSecondary.copy(alpha = 0.45f)
        tintOverride != null -> tintOverride
        else -> FrameScopeColors.SelectionBlue
    }
    val textTint = when {
        !enabled -> FrameScopeColors.TextSecondary.copy(alpha = 0.45f)
        else -> FrameScopeColors.TextPrimary
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = FrameScopeColors.InnerSurface,
        border = BorderStroke(1.dp, FrameScopeColors.BorderSubtle),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = textTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
