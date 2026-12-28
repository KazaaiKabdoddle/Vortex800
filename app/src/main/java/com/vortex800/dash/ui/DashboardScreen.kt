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
    onWidgetUpdated: (DashboardWidget) -> Unit,
    onEditWidget: (DashboardWidget) -> Unit,
) {
    val density = LocalDensity.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    if (isLandscape) {
        // Landscape occupies only the visible area left by the compact app chrome. The cutout
        // inset is local to this canvas, so stored widget geometry is relative to its safe bounds.
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(hexToColor(profile.globalBackgroundColorHex, MaterialTheme.colorScheme.background)),
        ) {
            val canvasWidthDp = maxWidth.value
            val canvasHeightDp = maxHeight.value
            val landscapeLayouts = remember(profile.widgets, canvasWidthDp, canvasHeightDp) {
                resolveLandscapeLayouts(profile.widgets, canvasWidthDp, canvasHeightDp)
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
                        ?: LandscapeWidgetBounds(8f, 8f, 120f, 72f)
                    // These proxy dimensions are only for Compose placement and gesture math.
                    // The update callback writes exclusively to landscape* fields, leaving all
                    // portrait coordinates and dimensions unchanged.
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
                        maxHeightDp = canvasHeightDp,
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

    // For newly added/unconfigured panels, search safe grid cells around already-positioned panels.
    // Existing user landscape coordinates remain fixed and are never overwritten by auto-placement.
    val margin = minOf(8f, width / 12f, height / 10f).coerceAtLeast(2f)
    val gap = minOf(8f, width / 24f, height / 20f).coerceAtLeast(2f)
    val minCellWidth = minOf(112f, (width - 2f * margin).coerceAtLeast(1f))
    val minCellHeight = minOf(56f, (height - 2f * margin).coerceAtLeast(1f))
    val maxCols = floor((width - 2f * margin + gap) / (minCellWidth + gap)).toInt().coerceAtLeast(1).coerceAtMost(6)
    val maxRows = floor((height - 2f * margin + gap) / (minCellHeight + gap)).toInt().coerceAtLeast(1).coerceAtMost(6)
    val cellWidth = ((width - 2f * margin - gap * (maxCols - 1)) / maxCols).coerceAtLeast(1f)
    val cellHeight = ((height - 2f * margin - gap * (maxRows - 1)) / maxRows).coerceAtLeast(1f)
    val occupied = result.values.toMutableList()

    unconfigured.forEach { widget ->
        var candidate: LandscapeWidgetBounds? = null
        outer@ for (row in 0 until maxRows) {
            for (column in 0 until maxCols) {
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
            x = (width - minCellWidth - margin).coerceAtLeast(0f),
            y = (height - minCellHeight - margin).coerceAtLeast(0f),
            width = minCellWidth,
            height = minCellHeight,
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
    val margin = minOf(8f, width / 12f, height / 10f).coerceAtLeast(2f)
    val gap = minOf(8f, width / 24f, height / 20f).coerceAtLeast(2f)
    val rpmDial = widgets.firstOrNull { it.pidType == PidType.RPM && it.gaugeStyle == GaugeStyle.ANALOG_DIAL }

    if (rpmDial != null && widgets.size > 1) {
        val dialSize = minOf(190f, (height - 2f * margin).coerceAtLeast(1f), (width * 0.30f).coerceAtLeast(1f))
        val rightStart = margin + dialSize + gap
        val rightWidth = (width - rightStart - margin).coerceAtLeast(1f)
        val remaining = widgets.filterNot { it.id == rpmDial.id }
        val possibleCols = floor((rightWidth + gap) / (112f + gap)).toInt().coerceAtLeast(1).coerceAtMost(4)
        val rowsFit = floor((height - 2f * margin + gap) / (56f + gap)).toInt().coerceAtLeast(1)
        val desiredCols = ceil(remaining.size.toDouble() / rowsFit).toInt().coerceAtLeast(1)
        val columns = minOf(remaining.size, possibleCols, maxOf(desiredCols, minOf(remaining.size, 3)))
        val rows = ceil(remaining.size.toDouble() / columns).toInt().coerceAtLeast(1)
        val tileWidth = ((rightWidth - gap * (columns - 1)) / columns).coerceAtLeast(1f)
        val tileHeight = ((height - 2f * margin - gap * (rows - 1)) / rows).coerceAtLeast(1f)

        // The lead dial is used only when the remaining grid can still provide usable tile widths.
        if (tileWidth >= minOf(88f, rightWidth)) {
            val layout = linkedMapOf<String, LandscapeWidgetBounds>()
            layout[rpmDial.id] = LandscapeWidgetBounds(
                x = margin,
                y = ((height - dialSize) / 2f).coerceAtLeast(0f),
                width = dialSize,
                height = minOf(dialSize, height - 2f * margin).coerceAtLeast(1f),
            )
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
    }

    val possibleCols = floor((width - 2f * margin + gap) / (112f + gap)).toInt().coerceAtLeast(1).coerceAtMost(6)
    val rowsFit = floor((height - 2f * margin + gap) / (56f + gap)).toInt().coerceAtLeast(1)
    val desiredCols = ceil(widgets.size.toDouble() / rowsFit).toInt().coerceAtLeast(1)
    val columns = minOf(possibleCols, widgets.size, maxOf(desiredCols, minOf(widgets.size, 3))).coerceAtLeast(1)
    val rows = ceil(widgets.size.toDouble() / columns).toInt().coerceAtLeast(1)
    val tileWidth = ((width - 2f * margin - gap * (columns - 1)) / columns).coerceAtLeast(1f)
    val tileHeight = ((height - 2f * margin - gap * (rows - 1)) / rows).coerceAtLeast(1f)
    val gridWidth = columns * tileWidth + (columns - 1) * gap
    val gridHeight = rows * tileHeight + (rows - 1) * gap
    val startX = ((width - gridWidth) / 2f).coerceAtLeast(0f)
    val startY = ((height - gridHeight) / 2f).coerceAtLeast(0f)

    return widgets.mapIndexed { index, widget ->
        val column = index % columns
        val row = index / columns
        widget.id to LandscapeWidgetBounds(
            x = (startX + column * (tileWidth + gap)).coerceIn(0f, (width - tileWidth).coerceAtLeast(0f)),
            y = (startY + row * (tileHeight + gap)).coerceIn(0f, (height - tileHeight).coerceAtLeast(0f)),
            width = tileWidth,
            height = tileHeight,
        )
    }.toMap()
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
