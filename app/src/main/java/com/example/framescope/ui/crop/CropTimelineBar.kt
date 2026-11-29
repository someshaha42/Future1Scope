package com.example.framescope.ui.crop

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.framescope.crop.CropMediaType
import com.example.framescope.crop.PipOverlayTrack
import com.example.framescope.crop.TimelineSegment
import com.example.framescope.ui.components.NeumorphicGlassCard
import com.example.framescope.ui.theme.FrameScopeColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private data class SplitGapSelection(
    val trackId: String,
    val leftSegId: String,
    val rightSegId: String
)

@Composable
internal fun CropTimelineBar(
    sourceDurationMs: Long,
    totalTimelineDurationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPositionMs: Long,
    mainMediaType: CropMediaType,
    mainSegments: List<TimelineSegment>,
    mainThumbnails: List<Bitmap>,
    pipTracks: List<PipOverlayTrack>,
    selectedTrackId: String,
    selectedSegmentId: String?,
    selectedTrackVolume: Float,
    timelineZoomDpPerSec: Float,
    onScrubStart: () -> Unit,
    onScrubTo: (Long) -> Unit,
    onScrubEnd: () -> Unit,
    onSeek: (Long, Boolean) -> Unit,
    onTrimRangeChanged: (Long, Long) -> Unit,
    onTimelineZoomChanged: (Float) -> Unit,
    onSelectTrackAndSegment: (String, String?) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onDeleteSegment: (String, String) -> Unit,
    onDeleteSelected: () -> Unit,
    onMergeSegments: (String, String, String) -> Unit,
    onSelectedVolumeChanged: (Float) -> Unit,
    onResetSelectedTrack: () -> Unit,
    onPipStartMoved: (String, Long) -> Unit
) {
    val safeSourceDur = sourceDurationMs.coerceAtLeast(1L)
    val safeTotalDur = totalTimelineDurationMs.coerceAtLeast(1L)
    val safeStart = trimStartMs.coerceIn(0L, safeSourceDur)
    val safeEnd = trimEndMs.coerceIn(safeStart, safeSourceDur).let {
        if (it <= safeStart && safeSourceDur > 0L) safeSourceDur else it
    }
    val safePos = currentPositionMs.coerceIn(0L, safeTotalDur)

    var editingBound by remember { mutableStateOf<TrimTimeBound?>(null) }
    var isVolumeExpanded by remember { mutableStateOf(false) }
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

    val density = LocalDensity.current
    val pxPerSec = with(density) { timelineZoomDpPerSec.coerceIn(14f, 180f).dp.toPx() }
    val pxPerMs = (pxPerSec / 1_000f).coerceAtLeast(0.005f)
    val tapSlopPx = with(density) { 8.dp.toPx() }

    val latestPos by rememberUpdatedState(safePos)
    val latestTotalDur by rememberUpdatedState(safeTotalDur)
    val latestPxPerMs by rememberUpdatedState(pxPerMs)
    val latestZoomDp by rememberUpdatedState(timelineZoomDpPerSec)

    val zoomMultiplier = (timelineZoomDpPerSec / 38f).coerceIn(0.35f, 4.8f)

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
                if (mainMediaType == CropMediaType.VIDEO) {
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
                } else {
                    Text(
                        text = "Main",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = FrameScopeColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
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
                                val nextDp = if (timelineZoomDpPerSec < 55f) 76f else 38f
                                onTimelineZoomChanged(nextDp)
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

                if (mainMediaType == CropMediaType.VIDEO) {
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
                } else {
                    Text(
                        text = "${pipTracks.size} PIP",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = FrameScopeColors.SelectionBlue,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            // Scrollable Multi-Track Thumbnail Filmstrip Viewport with Fixed Center Playhead Needle
            val trackRowHeightDp = 46.dp
            val pipRowHeightDp = 38.dp
            val rulerHeightDp = 16.dp
            val trackSpacingDp = 6.dp
            val viewportHeightDp = rulerHeightDp + trackRowHeightDp +
                if (pipTracks.isNotEmpty()) {
                    (pipRowHeightDp + trackSpacingDp) * pipTracks.size.coerceAtMost(3)
                } else {
                    0.dp
                } + 8.dp

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(viewportHeightDp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0A0E16))
                    .border(1.dp, FrameScopeColors.BorderSubtle, RoundedCornerShape(12.dp))
                    .clipToBounds()
                    .testTag("crop_video_timeline")
                    .pointerInput(mainSegments.size, pipTracks.size) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var didDrag = false
                            var dragPosMs = latestPos.toDouble()
                            var scrubbingStarted = false

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.isEmpty()) break

                                    if (pressed.size >= 2) {
                                        val zoomDelta = event.calculateZoom()
                                        if (zoomDelta.isFinite() && abs(zoomDelta - 1f) > 0.004f) {
                                            didDrag = true
                                            onTimelineZoomChanged((latestZoomDp * zoomDelta).coerceIn(14f, 180f))
                                        }
                                        pressed.forEach { it.consume() }
                                    } else {
                                        val primary = pressed.first()
                                        val delta = primary.positionChange()
                                        if (abs(delta.x) > 0.1f) {
                                            if (!scrubbingStarted && abs(delta.x) > 0.5f) {
                                                scrubbingStarted = true
                                                onScrubStart()
                                            }
                                            didDrag = true
                                            primary.consume()
                                            val deltaMs = -(delta.x / latestPxPerMs)
                                            dragPosMs = (dragPosMs + deltaMs)
                                                .coerceIn(0.0, latestTotalDur.toDouble())
                                            onScrubTo(dragPosMs.roundToLong())
                                        }
                                    }
                                }
                            } finally {
                                if (scrubbingStarted || didDrag) {
                                    onScrubEnd()
                                }
                            }
                        }
                    }
            ) {
                val viewportWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val centerX = viewportWidthPx * 0.5f
                val playheadOffsetPx = centerX - (safePos * pxPerMs)

                // 1. Time Ruler Ticks
                val stepMs = when {
                    pxPerSec >= 110f -> 500L
                    pxPerSec >= 55f -> 1_000L
                    pxPerSec >= 26f -> 2_000L
                    else -> 5_000L
                }
                val rulerTickColor = Color.White.copy(alpha = 0.28f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rulerHeightDp)
                ) {
                    var t = 0L
                    while (t <= safeTotalDur) {
                        val x = playheadOffsetPx + t * pxPerMs
                        if (x in -10f..(size.width + 10f)) {
                            val isMajor = (t % (stepMs * 2L) == 0L)
                            drawLine(
                                color = rulerTickColor,
                                start = Offset(x, if (isMajor) 2.dp.toPx() else 6.dp.toPx()),
                                end = Offset(x, size.height),
                                strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx()
                            )
                        }
                        t += stepMs
                    }
                }

                // 2. Track Rows (Main on top, PIP tracks stacked cleanly below)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = rulerHeightDp + 2.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(trackSpacingDp)
                ) {
                    // Main Track Row
                    TimelineTrackRow(
                        trackId = MAIN_TRACK_ID,
                        label = if (mainMediaType == CropMediaType.VIDEO) "Main" else "Photo",
                        timelineStartMs = 0L,
                        segments = mainSegments,
                        thumbnails = mainThumbnails,
                        sourceDurationMs = safeSourceDur,
                        playheadOffsetPx = playheadOffsetPx,
                        pxPerMs = pxPerMs,
                        rowHeightDp = trackRowHeightDp,
                        isTrackSelected = selectedTrackId == MAIN_TRACK_ID,
                        selectedSegmentId = selectedSegmentId,
                        openGapMenu = openGapMenu,
                        onSelectSegment = { segId -> onSelectTrackAndSegment(MAIN_TRACK_ID, segId) },
                        onOpenGapMenu = { leftId, rightId ->
                            openGapMenu = SplitGapSelection(MAIN_TRACK_ID, leftId, rightId)
                        },
                        onDismissGapMenu = { openGapMenu = null },
                        onDeleteSegment = onDeleteSegment,
                        onMergeSegments = onMergeSegments
                    )

                    // Stacked PIP Track Rows
                    pipTracks.forEachIndexed { idx, pip ->
                        TimelineTrackRow(
                            trackId = pip.id,
                            label = "PIP ${idx + 1}",
                            timelineStartMs = pip.timelineStartMs,
                            segments = pip.segments,
                            thumbnails = pip.thumbnails,
                            sourceDurationMs = pip.media.durationMs.coerceAtLeast(pip.totalDurationMs),
                            playheadOffsetPx = playheadOffsetPx,
                            pxPerMs = pxPerMs,
                            rowHeightDp = pipRowHeightDp,
                            isTrackSelected = selectedTrackId == pip.id,
                            selectedSegmentId = selectedSegmentId,
                            openGapMenu = openGapMenu,
                            onSelectSegment = { segId -> onSelectTrackAndSegment(pip.id, segId) },
                            onOpenGapMenu = { leftId, rightId ->
                                openGapMenu = SplitGapSelection(pip.id, leftId, rightId)
                            },
                            onDismissGapMenu = { openGapMenu = null },
                            onDeleteSegment = onDeleteSegment,
                            onMergeSegments = onMergeSegments,
                            onDragPipOffset = { deltaPx ->
                                val deltaMs = (deltaPx / pxPerMs).roundToLong()
                                if (deltaMs != 0L) {
                                    onPipStartMoved(pip.id, (pip.timelineStartMs + deltaMs).coerceAtLeast(0L))
                                }
                            }
                        )
                    }
                }

                // 3. Fixed Center Playhead Needle (White shaft + blue accent cap)
                val needleCapBlue = FrameScopeColors.SelectionBlue
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    val cx = size.width * 0.5f
                    drawLine(
                        color = Color.White,
                        start = Offset(cx, 0f),
                        end = Offset(cx, size.height),
                        strokeWidth = 2.2.dp.toPx()
                    )
                    drawCircle(
                        color = needleCapBlue,
                        radius = 4.5.dp.toPx(),
                        center = Offset(cx, 5.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.dp.toPx(),
                        center = Offset(cx, 5.dp.toPx())
                    )
                }
            }

            // Inline Volume Control Slider for Selected Track (Main or PIP)
            AnimatedVisibility(visible = isVolumeExpanded) {
                val trackLabel = if (selectedTrackId == MAIN_TRACK_ID) "Main Audio" else "PIP Audio"
                val volPct = (selectedTrackVolume * 100f).roundToInt().coerceIn(0, 100)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = FrameScopeColors.InnerSurface,
                    border = BorderStroke(1.dp, FrameScopeColors.BorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("timeline_volume_panel")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (selectedTrackVolume <= 0.01f) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = "Toggle mute",
                            tint = FrameScopeColors.SelectionBlue,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onSelectedVolumeChanged(if (selectedTrackVolume <= 0.01f) 1f else 0f)
                                }
                        )
                        Text(
                            text = trackLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            ),
                            color = FrameScopeColors.TextPrimary,
                            maxLines = 1
                        )
                        Slider(
                            value = selectedTrackVolume.coerceIn(0f, 1f),
                            onValueChange = onSelectedVolumeChanged,
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = FrameScopeColors.SelectionBlue,
                                inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("crop_volume_slider")
                        )
                        Text(
                            text = "$volPct%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Default,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = FrameScopeColors.SelectionBlue
                        )
                    }
                }
            }

            // Contextual 4-Button Timeline Action Bar: Split | Delete | Volume | Reset
            val canSplitSelected = if (selectedTrackId == MAIN_TRACK_ID) {
                mainMediaType == CropMediaType.VIDEO && mainSegments.isNotEmpty()
            } else {
                pipTracks.any { it.id == selectedTrackId }
            }
            val canDeleteSelected = if (selectedTrackId == MAIN_TRACK_ID) {
                mainSegments.size > 1
            } else {
                pipTracks.any { it.id == selectedTrackId }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimelineBarActionButton(
                    icon = Icons.Rounded.ContentCut,
                    label = "Split",
                    enabled = canSplitSelected,
                    active = false,
                    testTag = "timeline_split_button",
                    onClick = onSplitAtPlayhead,
                    modifier = Modifier.weight(1f)
                )
                TimelineBarActionButton(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Delete",
                    enabled = canDeleteSelected,
                    active = false,
                    tintOverride = if (canDeleteSelected) FrameScopeColors.SpecRedText else null,
                    testTag = "timeline_delete_button",
                    onClick = onDeleteSelected,
                    modifier = Modifier.weight(1f)
                )
                TimelineBarActionButton(
                    icon = if (selectedTrackVolume <= 0.01f) {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    label = "Volume",
                    enabled = true,
                    active = isVolumeExpanded,
                    testTag = "timeline_volume_button",
                    onClick = { isVolumeExpanded = !isVolumeExpanded },
                    modifier = Modifier.weight(1f)
                )
                TimelineBarActionButton(
                    icon = Icons.Rounded.RestartAlt,
                    label = "Reset",
                    enabled = true,
                    active = false,
                    testTag = "timeline_reset_button",
                    onClick = onResetSelectedTrack,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TimelineTrackRow(
    trackId: String,
    label: String,
    timelineStartMs: Long,
    segments: List<TimelineSegment>,
    thumbnails: List<Bitmap>,
    sourceDurationMs: Long,
    playheadOffsetPx: Float,
    pxPerMs: Float,
    rowHeightDp: androidx.compose.ui.unit.Dp,
    isTrackSelected: Boolean,
    selectedSegmentId: String?,
    openGapMenu: SplitGapSelection?,
    onSelectSegment: (String) -> Unit,
    onOpenGapMenu: (String, String) -> Unit,
    onDismissGapMenu: () -> Unit,
    onDeleteSegment: (String, String) -> Unit,
    onMergeSegments: (String, String, String) -> Unit,
    onDragPipOffset: ((Float) -> Unit)? = null
) {
    val density = LocalDensity.current
    val gapWidthPx = with(density) { 10.dp.toPx() }
    val safeSourceDur = sourceDurationMs.coerceAtLeast(1L)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeightDp)
            .clipToBounds()
    ) {
        var accTimelineMs = timelineStartMs
        segments.forEachIndexed { idx, seg ->
            val segStartMs = accTimelineMs
            val segDurMs = seg.durationMs
            val segEndMs = segStartMs + segDurMs
            accTimelineMs = segEndMs

            val leftPadPx = if (idx > 0) gapWidthPx * 0.5f else 0f
            val rightPadPx = if (idx < segments.lastIndex) gapWidthPx * 0.5f else 0f

            val rawLeftPx = playheadOffsetPx + segStartMs * pxPerMs + leftPadPx
            val rawWidthPx = (segDurMs * pxPerMs - leftPadPx - rightPadPx).coerceAtLeast(12f)
            val widthDp = with(density) { rawWidthPx.toDp() }
            val isSegSelected = isTrackSelected && (selectedSegmentId == seg.id || (selectedSegmentId == null && idx == 0))

            // Segment Thumbnail Strip Pill
            Box(
                modifier = Modifier
                    .offset { IntOffset(rawLeftPx.roundToInt(), 0) }
                    .width(widthDp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (trackId == MAIN_TRACK_ID) Color(0xFF192234) else Color(0xFF1D2C3A)
                    )
                    .border(
                        width = if (isSegSelected) 2.dp else 1.dp,
                        color = when {
                            isSegSelected -> Color.White
                            isTrackSelected -> FrameScopeColors.SelectionBlue
                            else -> Color.White.copy(alpha = 0.25f)
                        },
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelectSegment(seg.id) }
                    .testTag("timeline_seg_${trackId}_$idx")
            ) {
                // Tiled Filmstrip Thumbnails mapped to this segment's source interval
                val tileWidthPx = with(density) { (rowHeightDp * 1.1f).toPx() }.coerceAtLeast(24f)
                val tileCount = ceil(rawWidthPx / tileWidthPx).toInt().coerceIn(1, 24)
                Row(modifier = Modifier.fillMaxSize()) {
                    for (tileIdx in 0 until tileCount) {
                        val fracWithinSeg = (tileIdx + 0.5f) / tileCount.toFloat()
                        val srcMs = seg.sourceStartMs + (segDurMs * fracWithinSeg)
                        val thumbBmp = if (thumbnails.isNotEmpty()) {
                            val tFrac = (srcMs.toFloat() / safeSourceDur.toFloat()).coerceIn(0f, 1f)
                            val bmpIdx = (tFrac * (thumbnails.size - 1)).roundToInt().coerceIn(0, thumbnails.size - 1)
                            thumbnails[bmpIdx].takeIf { !it.isRecycled }
                        } else {
                            null
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            if (thumbBmp != null) {
                                val img = remember(thumbBmp) { thumbBmp.asImageBitmap() }
                                Image(
                                    bitmap = img,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Compact track/clip label pill on left corner
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.58f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(3.dp)
                ) {
                    Text(
                        text = if (segments.size > 1) "$label #${idx + 1}" else label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (isSegSelected) FrameScopeColors.SelectionBlue else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }

                // Left-edge position drag grip on first segment of a selected PIP track
                if (onDragPipOffset != null && isTrackSelected && idx == 0) {
                    val latestDragPip by rememberUpdatedState(onDragPipOffset)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(16.dp)
                            .fillMaxHeight()
                            .background(FrameScopeColors.SelectionBlue.copy(alpha = 0.9f))
                            .pointerInput(trackId) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false).consume()
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val primary = event.changes.firstOrNull() ?: break
                                        if (!primary.pressed) {
                                            primary.consume()
                                            break
                                        }
                                        val d = primary.positionChange()
                                        if (abs(d.x) > 0.2f) {
                                            primary.consume()
                                            latestDragPip(d.x)
                                        }
                                    }
                                }
                            }
                            .testTag("pip_timeline_move_handle_$trackId")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 16.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White)
                        )
                    }
                }
            }

            // Visible Split Seam Divider between idx and idx+1 (tappable for Delete Left / Delete Right / Merge)
            if (idx < segments.lastIndex) {
                val nextSeg = segments[idx + 1]
                val seamCenterX = playheadOffsetPx + segEndMs * pxPerMs
                val seamBoxWidthPx = with(density) { 22.dp.toPx() }
                val isMenuOpen = openGapMenu?.trackId == trackId &&
                    openGapMenu.leftSegId == seg.id &&
                    openGapMenu.rightSegId == nextSeg.id

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset((seamCenterX - seamBoxWidthPx * 0.5f).roundToInt(), 0) }
                        .width(22.dp)
                        .fillMaxHeight()
                        .clickable { onOpenGapMenu(seg.id, nextSeg.id) }
                        .testTag("timeline_split_seam_${trackId}_$idx")
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, FrameScopeColors.SelectionBlue),
                        modifier = Modifier.size(width = 7.dp, height = 22.dp)
                    ) {}

                    DropdownMenu(
                        expanded = isMenuOpen,
                        onDismissRequest = onDismissGapMenu,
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
                                onDismissGapMenu()
                                onDeleteSegment(trackId, seg.id)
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
                                onDismissGapMenu()
                                onDeleteSegment(trackId, nextSeg.id)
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
                                onDismissGapMenu()
                                onMergeSegments(trackId, seg.id, nextSeg.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineBarActionButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tintOverride: Color? = null
) {
    val contentTint = when {
        !enabled -> FrameScopeColors.TextSecondary.copy(alpha = 0.45f)
        active -> Color.White
        tintOverride != null -> tintOverride
        else -> FrameScopeColors.SelectionBlue
    }
    val textTint = when {
        !enabled -> FrameScopeColors.TextSecondary.copy(alpha = 0.45f)
        active -> Color.White
        else -> FrameScopeColors.TextPrimary
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) FrameScopeColors.SelectionBlue else FrameScopeColors.InnerSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) FrameScopeColors.SelectionBlue else FrameScopeColors.BorderSubtle
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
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
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = textTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
