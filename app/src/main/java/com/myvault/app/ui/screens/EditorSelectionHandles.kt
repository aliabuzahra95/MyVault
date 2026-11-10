package com.myvault.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.SecureFlagPolicy

internal fun editorSelectionVelocity(y: Float, top: Float, bottom: Float, band: Float, maxSpeed: Float): Float {
    if (bottom <= top || band <= 0f) return 0f
    val edge = minOf(band, (bottom - top) / 3f)
    return when {
        y < top + edge -> -maxSpeed * ((top + edge - y) / edge).coerceIn(0f, 1f)
        y > bottom - edge -> maxSpeed * ((y - bottom + edge) / edge).coerceIn(0f, 1f)
        else -> 0f
    }
}

internal fun editorExtendedSelection(selection: TextRange, movingStart: Boolean, offset: Int): TextRange =
    if (movingStart) TextRange(offset, selection.end) else TextRange(selection.start, offset)

internal fun editorExtendSelectionWithAnchor(
    fixedAnchor: Int,
    currentOffset: Int,
    fallback: TextRange,
): TextRange {
    val start = minOf(fixedAnchor, currentOffset)
    val end = maxOf(fixedAnchor, currentOffset)
    return if (start == end) fallback else TextRange(start, end)
}

/** Native TextField still owns editing/selection; these handles add outer-viewport edge scrolling. */
@Composable
internal fun EditorSelectionHandles(
    value: TextFieldValue,
    layout: TextLayoutResult?,
    mapping: OffsetMapping,
    fieldOrigin: Offset,
    viewport: Rect,
    scroll: ScrollableState,
    color: Color,
    onDragActive: (Boolean) -> Unit,
    onSelection: (TextRange) -> Unit,
) {
    if (value.selection.collapsed || layout == null || viewport.height <= 2f) return
    val currentValue by rememberUpdatedState(value)
    val currentLayout by rememberUpdatedState(layout)
    val currentMapping by rememberUpdatedState(mapping)
    val currentSelection by rememberUpdatedState(onSelection)
    val currentDragActive by rememberUpdatedState(onDragActive)
    val currentFieldOrigin by rememberUpdatedState(fieldOrigin)
    val currentViewport by rememberUpdatedState(viewport)

    var draggingStart by remember { mutableStateOf<Boolean?>(null) }
    var draggingFixedAnchor by remember { mutableIntStateOf(0) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var contentOrigin by remember { mutableStateOf(Offset.Zero) }
    var dragScroll by remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    val handleBoxDp = 48.dp
    val handleBoxPx = with(density) { handleBoxDp.toPx() }
    val edgeBand = with(density) { 56.dp.toPx() }
    val maxSpeed = with(density) { 750.dp.toPx() }

    // Use windowType 1005 (TYPE_APPLICATION_ABOVE_SUB_PANEL) so custom handles are layered above native handles
    val handlePopupProperties = remember {
        PopupProperties(
            focusable = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            securePolicy = SecureFlagPolicy.Inherit,
            excludeFromSystemGesture = true,
            clippingEnabled = false,
            usePlatformDefaultWidth = false,
            windowType = 1005,
            windowToken = null,
        )
    }

    fun extend() {
        if (draggingStart == null) return
        val anchor = draggingFixedAnchor
        val yInViewport = pointer.y.coerceIn(currentViewport.top, currentViewport.bottom)
        val position = Offset(
            (pointer.x - contentOrigin.x).coerceAtLeast(0f),
            (yInViewport - contentOrigin.y + dragScroll).coerceAtLeast(0f)
        )
        val transformedOffset = currentLayout.getOffsetForPosition(position)
        val rawOffset = currentMapping.transformedToOriginal(transformedOffset)
            .coerceIn(0, currentValue.text.length)
        val newSelection = editorExtendSelectionWithAnchor(anchor, rawOffset, currentValue.selection)
        if (!newSelection.collapsed && newSelection != currentValue.selection) {
            currentSelection(newSelection)
        }
    }

    LaunchedEffect(draggingStart) {
        if (draggingStart == null) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (draggingStart != null) {
            val nowNanos = withFrameNanos { it }
            if (draggingStart == null) break
            val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.032f)
            lastNanos = nowNanos
            val velocity = editorSelectionVelocity(
                pointer.y,
                currentViewport.top,
                currentViewport.bottom,
                edgeBand,
                maxSpeed
            )
            if (velocity != 0f) {
                val scrolled = scroll.scrollBy(velocity * dt)
                dragScroll += scrolled
                extend()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            currentDragActive(false)
        }
    }

    for (isStart in listOf(true, false)) {
        key(isStart) {
            val currentSel = value.selection
            val selStart = minOf(currentSel.start, currentSel.end)
            val selEnd = maxOf(currentSel.start, currentSel.end)
            val targetOffset = if (isStart) selStart else selEnd
            val transformedOffset = mapping.originalToTransformed(targetOffset)
            val cursorRect = layout.getCursorRect(transformedOffset)
            val anchor = fieldOrigin + Offset(cursorRect.left, cursorRect.bottom)
            val visible = anchor.y in (viewport.top - 16f)..(viewport.bottom + 16f)

            if (visible || draggingStart == isStart) {
                val isCurrentlyDragging = draggingStart == isStart
                val provider = remember(isCurrentlyDragging, isCurrentlyDragging.let { if (it) pointer else anchor }) {
                    object : PopupPositionProvider {
                        override fun calculatePosition(
                            anchorBounds: IntRect,
                            windowSize: IntSize,
                            layoutDirection: LayoutDirection,
                            popupContentSize: IntSize
                        ): IntOffset {
                            return if (isCurrentlyDragging) {
                                IntOffset(
                                    (pointer.x - handleBoxPx / 2f).toInt(),
                                    (pointer.y - handleBoxPx / 2f).toInt()
                                )
                            } else {
                                IntOffset(
                                    (anchor.x - handleBoxPx / 2f).toInt(),
                                    anchor.y.toInt()
                                )
                            }
                        }
                    }
                }

                Popup(
                    popupPositionProvider = provider,
                    properties = handlePopupProperties,
                ) {
                    Canvas(
                        modifier = Modifier
                            .size(handleBoxDp)
                            .testTag(if (isStart) "EditorSelectionStart" else "EditorSelectionEnd")
                            .pointerInput(isStart) {
                                detectDragGestures(
                                    onDragStart = {
                                        val sel = currentValue.selection
                                        val sMin = minOf(sel.start, sel.end)
                                        val sMax = maxOf(sel.start, sel.end)
                                        draggingFixedAnchor = if (isStart) sMax else sMin
                                        contentOrigin = currentFieldOrigin
                                        dragScroll = 0f
                                        pointer = anchor + Offset(0f, handleBoxPx / 2f)
                                        draggingStart = isStart
                                        currentDragActive(true)
                                    },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        pointer += delta
                                        extend()
                                    },
                                    onDragEnd = {
                                        draggingStart = null
                                        currentDragActive(false)
                                    },
                                    onDragCancel = {
                                        draggingStart = null
                                        currentDragActive(false)
                                    },
                                )
                            }
                    ) {
                        val cx = size.width / 2f
                        val radius = 10.dp.toPx()
                        val cy = radius + 2.dp.toPx()

                        val path = Path().apply {
                            moveTo(cx, 0f)
                            lineTo(cx + radius, cy)
                            arcTo(
                                rect = Rect(cx - radius, cy - radius, cx + radius, cy + radius),
                                startAngleDegrees = 0f,
                                sweepAngleDegrees = 180f,
                                forceMoveTo = false
                            )
                            lineTo(cx, 0f)
                            close()
                        }

                        // Outline for visibility on both dark and light editor themes
                        drawPath(path, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 2.dp.toPx()))
                        drawPath(path, color = color)
                    }
                }
            }
        }
    }
}
