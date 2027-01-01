package com.vortex800.dash.ui

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.vortex800.dash.model.DashboardProfile
import com.vortex800.dash.model.DashboardWidget
import com.vortex800.dash.model.GaugeStyle
import com.vortex800.dash.model.PidType
import com.vortex800.dash.repository.ObdRepository
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
internal fun DashboardScreen(
    profile: DashboardProfile,
    repository: ObdRepository,
    editMode: Boolean,
    fullScreenHud: Boolean,
    onToggleFullScreenHud: () -> Unit,
    onWidgetUpdated: (DashboardWidget) -> Unit,
    onEditWidget: (DashboardWidget) -> Unit,
) {
    val density = LocalDensity.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (isLandscape) {
        // The viewport remains fixed while the canvas grows to accommodate additional rows.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewportHeightDp = maxHeight.value
            val canvasWidthEstimateDp = maxWidth.value.coerceAtLeast(1f)
            val hasLeadDial = profile.widgets.any { it.pidType == PidType.RPM && it.gaugeStyle == GaugeStyle.ANALOG_DIAL }
            val usableWidthEstimate = if (hasLeadDial && profile.widgets.size > 1) canvasWidthEstimateDp * 0.68f else canvasWidthEstimateDp
            val estimatedColumns = floor((usableWidthEstimate - 16f + 8f) / (120f + 8f)).toInt().coerceAtLeast(1)
            val estimatedRows = ceil(profile.widgets.size.toDouble() / estimatedColumns).toInt().coerceAtLeast(1)
            val maxConfiguredBottom = profile.widgets.maxOfOrNull { widget ->
                if (widget.hasLandscapeGeometry()) (widget.landscapeYOffsetDp ?: 0f) + (widget.landscapeHeightDp ?: widget.heightDp)
                else 0f
            } ?: 0f
            val unconfiguredCount = profile.widgets.count { !it.hasLandscapeGeometry() }
            val configuredLayoutHeight = if (profile.widgets.any { it.hasLandscapeGeometry() }) {
                maxConfiguredBottom + unconfiguredCount * 124f + 24f
            } else 0f
            val canvasHeightDp = maxOf(
                viewportHeightDp,
                configuredLayoutHeight,
                16f + estimatedRows * 116f + (estimatedRows - 1).coerceAtLeast(0) * 8f + 24f,
            )
            Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().height(canvasHeightDp.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(hexToColor(profile.globalBackgroundColorHex, MaterialTheme.colorScheme.background)),
                ) {
                    val canvasWidthDp = maxWidth.value
                    val canvasHeight = maxHeight.value
                    val landscapeLayouts = remember(profile.widgets, canvasWidthDp, canvasHeight) {
                        resolveLandscapeLayouts(profile.widgets, canvasWidthDp, canvasHeight)
                    }

                    if (editMode) {
                        val gridColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f)
                        Canvas(Modifier.fillMaxSize()) {
                            val step = with(density) { profile.gridSizeDp.coerceAtLeast(4).dp.toPx() }
                            var x = 0f
                            while (x <= size.width) {
                                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                                x += step
                            }
                            var y = 0f
                            while (y <= size.height) {
                                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                                y += step
                            }
                        }
                    }

                    profile.widgets.forEach { originalWidget ->
                        key(originalWidget.id) {
                            val bounds = landscapeLayouts[originalWidget.id]
                                ?: LandscapeWidgetBounds(8f, 8f, 120f, 116f)
                            val placedWidget = originalWidget.copy(
                                xOffsetDp = bounds.x,
                                yOffsetDp = bounds.y,
                                widthDp = bounds.width,
                                heightDp = bounds.height,
                                landscapeXOffsetDp = bounds.x,
                                landscapeYOffsetDp = bounds.y,
                                landscapeWidthDp = bounds.width,
                                landscapeHeightDp = bounds.height,
                            )
                            DashboardWidgetFrame(
                                widget = placedWidget,
                                sourceWidget = originalWidget,
                                isLandscape = true,
                                profile = profile,
                                repository = repository,
                                editMode = editMode,
                                snapToGrid = profile.snapToGrid,
                                maxWidthDp = canvasWidthDp,
                                maxHeightDp = canvasHeight,
                                onWidgetUpdated = { changed ->
                                    onWidgetUpdated(
                                        originalWidget.copy(
                                            landscapeXOffsetDp = changed.xOffsetDp,
                                            landscapeYOffsetDp = changed.yOffsetDp,
                                            landscapeWidthDp = changed.widthDp,
                                            landscapeHeightDp = changed.heightDp,
                                        ),
                                    )
                                },
                                onEditWidget = onEditWidget,
                                modifier = Modifier.offset {
                                    IntOffset((bounds.x * density.density).roundToInt(), (bounds.y * density.density).roundToInt())
                                }.size(bounds.width.dp, bounds.height.dp),
                            )
                        }
                    }
                    if (profile.widgets.isEmpty()) {
                        Text(
                            "No panels yet. Enter Edit Mode and tap + Add Panel.",
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                    if (!editMode && !fullScreenHud) {
                        TextButton(onClick = onToggleFullScreenHud, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { Text("⛶", fontWeight = FontWeight.Black) }
                    }
                }
            }
        }
    } else {
        // Portrait path intentionally retains its existing coordinate source, canvas height,
        // vertical scrolling, snapping, and drag/resize behavior.
        val canvasHeightDp = maxOf(
            520f,
            (profile.widgets.maxOfOrNull { it.yOffsetDp + it.heightDp } ?: 400f) + 24f,
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().height(canvasHeightDp.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(hexToColor(profile.globalBackgroundColorHex, MaterialTheme.colorScheme.background)),
            ) {
                val canvasWidthDp = maxWidth.value
                if (editMode) {
                    val gridColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.07f)
                    Canvas(Modifier.fillMaxSize()) {
                        val step = with(density) { profile.gridSizeDp.coerceAtLeast(4).dp.toPx() }
                        var x = 0f
                        while (x <= size.width) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                            x += step
                        }
                        var y = 0f
                        while (y <= size.height) {
                            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                            y += step
                        }
                    }
                }
                profile.widgets.forEach { originalWidget ->
                    key(originalWidget.id) {
                        val x = originalWidget.xOffsetDp.coerceIn(0f, (canvasWidthDp - originalWidget.widthDp).coerceAtLeast(0f))
                        val widget = if (x == originalWidget.xOffsetDp) originalWidget else originalWidget.copy(xOffsetDp = x)
                        DashboardWidgetFrame(
                            widget = widget,
                            profile = profile,
                            repository = repository,
                            editMode = editMode,
                            snapToGrid = profile.snapToGrid,
                            maxWidthDp = canvasWidthDp,
                            maxHeightDp = canvasHeightDp,
                            onWidgetUpdated = onWidgetUpdated,
                            onEditWidget = onEditWidget,
                            modifier = Modifier.offset { IntOffset((x * density.density).roundToInt(), (widget.yOffsetDp * density.density).roundToInt()) }
                                .size(widget.widthDp.coerceAtLeast(112f).dp, widget.heightDp.coerceAtLeast(72f).dp),
                        )
                    }
                }
                if (profile.widgets.isEmpty()) {
                    Text(
                        "No panels yet. Enter Edit Mode and tap + Add Panel.",
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                }
                if (!editMode && !fullScreenHud) {
                    TextButton(onClick = onToggleFullScreenHud, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) { Text("⛶", fontWeight = FontWeight.Black) }
                }
            }
            if (editMode) {
                Text(
                    "EDIT MODE · Drag MOVE to reposition · drag the lower-right corner to resize · use ⚙ to configure each panel.",
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                )
            } else {
                Text(
                    "DRIVE MODE · Panels locked · Live values are adapter/PCM responses unless Simulator Mode is explicitly active.",
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private data class LandscapeWidgetBounds(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

private fun DashboardWidget.hasLandscapeGeometry(): Boolean =
    landscapeXOffsetDp != null && landscapeYOffsetDp != null &&
        landscapeWidthDp != null && landscapeHeightDp != null

/** Resolves missing landscape geometry without writing the automatic placement into the profile. */
private fun resolveLandscapeLayouts(
    widgets: List<DashboardWidget>,
    canvasWidthDp: Float,
    canvasHeightDp: Float,
): Map<String, LandscapeWidgetBounds> {
    if (widgets.isEmpty()) return emptyMap()
    val width = canvasWidthDp.coerceAtLeast(1f)
    val height = canvasHeightDp.coerceAtLeast(1f)
    val configured = widgets.filter { it.hasLandscapeGeometry() }
    val unconfigured = widgets.filterNot { it.hasLandscapeGeometry() }
    val result = linkedMapOf<String, LandscapeWidgetBounds>()

    configured.forEach { widget ->
        val panelWidth = (widget.landscapeWidthDp ?: widget.widthDp).coerceIn(minOf(112f, width), width)
        val panelHeight = (widget.landscapeHeightDp ?: widget.heightDp).coerceIn(minOf(56f, height), height)
        val x = (widget.landscapeXOffsetDp ?: 0f).coerceIn(0f, (width - panelWidth).coerceAtLeast(0f))
        val y = (widget.landscapeYOffsetDp ?: 0f).coerceIn(0f, (height - panelHeight).coerceAtLeast(0f))
        result[widget.id] = LandscapeWidgetBounds(x, y, panelWidth, panelHeight)
    }
    if (unconfigured.isEmpty()) return result

    if (configured.isEmpty()) {
        return buildAutomaticLandscapeGrid(widgets, width, height)
    }

    // New panels use consistent-width columns and 116dp rows. The canvas height is expanded
    // above to make later rows available instead of squeezing new widgets into a final column.
    val margin = 8f
    val gap = 8f
    val columns = floor((width - 2f * margin + gap) / (112f + gap)).toInt().coerceAtLeast(1).coerceAtMost(6)
    val cellWidth = ((width - 2f * margin - gap * (columns - 1)) / columns).coerceAtLeast(1f)
    val cellHeight = 116f
    val maxRows = ceil((height - 2f * margin + gap) / (cellHeight + gap)).toInt().coerceAtLeast(1)
    val occupied = result.values.toMutableList()

    unconfigured.forEach { widget ->
        var candidate: LandscapeWidgetBounds? = null
        outer@ for (row in 0 until maxRows) {
            for (column in 0 until columns) {
                val bounds = LandscapeWidgetBounds(
                    x = margin + column * (cellWidth + gap),
                    y = margin + row * (cellHeight + gap),
                    width = cellWidth,
                    height = cellHeight,
                )
                if (bounds.x + bounds.width > width + 0.5f || bounds.y + bounds.height > height + 0.5f) continue
                if (occupied.none { intersects(bounds, it) }) {
                    candidate = bounds
                    break@outer
                }
            }
        }
        // A full canvas cannot fit an extra panel without moving or shrinking existing panels.
        // In that exceptional case use a deterministic, in-bounds compact cell as the best-effort
        // start position; the panel remains editable and its chosen position is saved on first drag.
        val chosen = candidate ?: LandscapeWidgetBounds(
            x = margin,
            y = (occupied.maxOfOrNull { it.y + it.height } ?: margin) + gap,
            width = cellWidth,
            height = cellHeight,
        )
        result[widget.id] = chosen
        occupied += chosen
    }
    return result
}

private fun intersects(a: LandscapeWidgetBounds, b: LandscapeWidgetBounds): Boolean =
    a.x < b.x + b.width && a.x + a.width > b.x &&
        a.y < b.y + b.height && a.y + a.height > b.y

/** Centered, responsive fallback grid for legacy JSON profiles whose new landscape fields are null. */
private fun buildAutomaticLandscapeGrid(
    widgets: List<DashboardWidget>,
    width: Float,
    height: Float,
): Map<String, LandscapeWidgetBounds> {
    if (widgets.isEmpty()) return emptyMap()
    val margin = 8f
    val gap = 8f
    val rpmDial = widgets.firstOrNull { it.pidType == PidType.RPM && it.gaugeStyle == GaugeStyle.ANALOG_DIAL }
    val remaining = if (rpmDial != null && widgets.size > 1) widgets.filterNot { it.id == rpmDial.id } else widgets
    val dialSize = if (rpmDial != null && widgets.size > 1) minOf(190f, (height - 2f * margin).coerceAtLeast(116f), (width * 0.30f).coerceAtLeast(116f)) else 0f
    val rightStart = if (rpmDial != null && widgets.size > 1) margin + dialSize + gap else margin
    val gridWidth = (width - rightStart - margin).coerceAtLeast(1f)
    val columns = floor((gridWidth - 2f * margin + gap) / (112f + gap)).toInt().coerceAtLeast(1).coerceAtMost(6)
    val tileWidth = ((gridWidth - gap * (columns - 1)) / columns).coerceAtLeast(1f)
    val tileHeight = 116f
    val layout = linkedMapOf<String, LandscapeWidgetBounds>()
    if (rpmDial != null && widgets.size > 1) {
        layout[rpmDial.id] = LandscapeWidgetBounds(
            x = margin,
            y = margin,
            width = dialSize,
            height = minOf(dialSize, 190f).coerceAtLeast(116f),
        )
    }
    remaining.forEachIndexed { index, widget ->
        val column = index % columns
        val row = index / columns
        layout[widget.id] = LandscapeWidgetBounds(
            x = rightStart + column * (tileWidth + gap),
            y = margin + row * (tileHeight + gap),
            width = tileWidth,
            height = tileHeight,
        )
    }
    return layout
}

@Composable
private fun DashboardWidgetFrame(
    widget: DashboardWidget,
    sourceWidget: DashboardWidget? = null,
    isLandscape: Boolean = false,
    profile: DashboardProfile,
    repository: ObdRepository,
    editMode: Boolean,
    snapToGrid: Boolean,
    maxWidthDp: Float,
    maxHeightDp: Float,
    onWidgetUpdated: (DashboardWidget) -> Unit,
    onEditWidget: (DashboardWidget) -> Unit,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val latestWidget by rememberUpdatedState(widget)
    val latestUpdate by rememberUpdatedState(onWidgetUpdated)
    val latestSnap by rememberUpdatedState(snapToGrid)
    val latestMaxWidth by rememberUpdatedState(maxWidthDp)
    val latestMaxHeight by rememberUpdatedState(maxHeightDp)
    val latestEdit by rememberUpdatedState(onEditWidget)
    val latestSource by rememberUpdatedState(sourceWidget)

    Box(modifier.shadow(if (editMode) 4.dp else 0.dp, RoundedCornerShape(12.dp))) {
        GaugePanel(
            widget = widget,
            readingFlow = repository.sensorFlow(widget.pidType),
            profile = profile,
            editMode = editMode,
            modifier = Modifier.fillMaxSize(),
        )
        if (editMode) {
            Box(
                modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp, top = 2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.95f))
                    .pointerInput(widget.id, isLandscape) {
                        var dragX = widget.xOffsetDp
                        var dragY = widget.yOffsetDp
                        detectDragGestures(
                            onDragStart = {
                                dragX = latestWidget.xOffsetDp
                                dragY = latestWidget.yOffsetDp
                            },
                            onDragEnd = {
                                if (latestSnap) {
                                    val grid = profile.gridSizeDp.coerceAtLeast(4).toFloat()
                                    dragX = (dragX / grid).roundToInt() * grid
                                    dragY = (dragY / grid).roundToInt() * grid
                                    latestUpdate(latestWidget.copy(xOffsetDp = dragX, yOffsetDp = dragY))
                                }
                            },
                            onDragCancel = { },
                        ) { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x / density.density
                            val dy = dragAmount.y / density.density
                            val current = latestWidget
                            dragX = (dragX + dx).coerceIn(0f, (latestMaxWidth - current.widthDp).coerceAtLeast(0f))
                            dragY = (dragY + dy).coerceIn(0f, (latestMaxHeight - current.heightDp).coerceAtLeast(0f))
                            if (latestSnap) {
                                val grid = profile.gridSizeDp.coerceAtLeast(4).toFloat()
                                val snappedX = ((dragX / grid).roundToInt() * grid).coerceIn(0f, (latestMaxWidth - current.widthDp).coerceAtLeast(0f))
                                val snappedY = ((dragY / grid).roundToInt() * grid).coerceIn(0f, (latestMaxHeight - current.heightDp).coerceAtLeast(0f))
                                latestUpdate(current.copy(xOffsetDp = snappedX, yOffsetDp = snappedY))
                            } else {
                                latestUpdate(current.copy(xOffsetDp = dragX, yOffsetDp = dragY))
                            }
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text("⠿ MOVE", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Black)
            }
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.96f)),
            ) {
                TextButton(
                    onClick = { latestEdit(latestSource ?: latestWidget) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text("⚙", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                }
            }
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).size(25.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, bottomEnd = 10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.96f))
                    .pointerInput(widget.id, isLandscape) {
                        var width = widget.widthDp
                        var height = widget.heightDp
                        detectDragGestures(
                            onDragStart = {
                                width = latestWidget.widthDp
                                height = latestWidget.heightDp
                            },
                            onDragEnd = {
                                if (latestSnap) {
                                    val grid = profile.gridSizeDp.coerceAtLeast(4).toFloat()
                                    width = (width / grid).roundToInt() * grid
                                    height = (height / grid).roundToInt() * grid
                                    latestUpdate(latestWidget.copy(widthDp = width.coerceIn(112f, (latestMaxWidth - latestWidget.xOffsetDp).coerceAtLeast(112f)), heightDp = height.coerceIn(72f, (latestMaxHeight - latestWidget.yOffsetDp).coerceAtLeast(72f))))
                                }
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            val current = latestWidget
                            width = (width + dragAmount.x / density.density).coerceIn(112f, (latestMaxWidth - current.xOffsetDp).coerceAtLeast(112f))
                            height = (height + dragAmount.y / density.density).coerceIn(72f, (latestMaxHeight - current.yOffsetDp).coerceAtLeast(72f))
                            if (latestSnap) {
                                val grid = profile.gridSizeDp.coerceAtLeast(4).toFloat()
                                val snappedWidth = (width / grid).roundToInt() * grid
                                val snappedHeight = (height / grid).roundToInt() * grid
                                latestUpdate(current.copy(widthDp = snappedWidth.coerceIn(112f, (latestMaxWidth - current.xOffsetDp).coerceAtLeast(112f)), heightDp = snappedHeight.coerceIn(72f, (latestMaxHeight - current.yOffsetDp).coerceAtLeast(72f))))
                            } else {
                                latestUpdate(current.copy(widthDp = width, heightDp = height))
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("↘", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black)
            }
        }
    }
}
