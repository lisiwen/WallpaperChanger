package com.example.wallpaperchanger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Velocity-adaptive precision slider:
 * - Normal / fast finger movement (> 280 px/s): 1:1 tracking for quick scrubbing.
 * - Slow finger movement (< 110 px/s): smoothly scales down to 0.25x (~4x finer precision)
 *   using an EMA-smoothed finger speed so fine-tuning feels steady and natural.
 */
@Composable
fun PrecisionSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onDragStart: () -> Unit = {},
    onValueChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    thumbColor: Color = Color.White,
    activeTrackColor: Color = Color.White,
    inactiveTrackColor: Color = Color.White.copy(alpha = 0.26f)
) {
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnStart by rememberUpdatedState(onDragStart)
    val latestOnFinish by rememberUpdatedState(onValueChangeFinished)
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var isDraggingState by remember { mutableStateOf(false) }

    val span = (range.endInclusive - range.start).coerceAtLeast(1e-5f)
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(range.start, range.endInclusive) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var lastX = down.position.x
                    var lastY = down.position.y
                    var totalDx = 0f
                    var totalDy = 0f
                    var lastTimeMs = down.uptimeMillis
                    var dragging = false
                    var smoothedSpeed = 240f
                    var curVal = latestValue.coerceIn(range.start, range.endInclusive)
                    val touchSlop = viewConfiguration.touchSlop.coerceAtLeast(8f)
                    val padPx = 11.dp.toPx()
                    val usableW = (trackWidthPx - padPx * 2f).coerceAtLeast(1f)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (!dragging && totalDx < touchSlop && totalDy < touchSlop) {
                                val tapFrac = ((down.position.x - padPx) / usableW).coerceIn(0f, 1f)
                                latestOnChange(range.start + tapFrac * span)
                            }
                            isDraggingState = false
                            if (dragging) {
                                latestOnFinish()
                            }
                            break
                        }

                        val dx = change.position.x - lastX
                        val dy = change.position.y - lastY
                        val dtMs = (change.uptimeMillis - lastTimeMs).coerceAtLeast(1L)
                        totalDx += abs(dx)
                        totalDy += abs(dy)

                        if (!dragging) {
                            if (totalDy > touchSlop && totalDy > totalDx * 1.15f) {
                                break
                            }
                            val horizSlop = (touchSlop * 0.65f).coerceAtLeast(6f)
                            if (totalDx > horizSlop && totalDx > totalDy * 1.35f) {
                                dragging = true
                                isDraggingState = true
                                latestOnStart()
                                change.consume()
                            } else {
                                lastX = change.position.x
                                lastY = change.position.y
                                lastTimeMs = change.uptimeMillis
                                continue
                            }
                        }

                        if (dragging) {
                            change.consume()
                        }
                        if (dragging && abs(dx) > 0.15f) {
                            val instSpeed = (abs(dx) / dtMs.toFloat()) * 1000f
                            smoothedSpeed = smoothedSpeed * 0.72f + instSpeed * 0.28f
                            val gain = when {
                                smoothedSpeed <= 110f -> 0.25f
                                smoothedSpeed >= 280f -> 1.0f
                                else -> 0.25f + ((smoothedSpeed - 110f) / 170f) * 0.75f
                            }
                            val dv = (dx / usableW) * span * gain
                            curVal = (curVal + dv).coerceIn(range.start, range.endInclusive)
                            latestOnChange(curVal)
                            lastX = change.position.x
                            lastY = change.position.y
                            lastTimeMs = change.uptimeMillis
                        } else if (abs(dx) > 0.15f || abs(dy) > 0.15f) {
                            lastX = change.position.x
                            lastY = change.position.y
                            lastTimeMs = change.uptimeMillis
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        ) {
            val pad = 11.dp.toPx()
            val cy = size.height * 0.5f
            val startX = pad
            val endX = (size.width - pad).coerceAtLeast(startX + 1f)
            val thumbX = startX + (endX - startX) * fraction
            val inactiveStroke = 4.dp.toPx()
            val activeStroke = 5.5.dp.toPx()

            drawLine(
                color = inactiveTrackColor,
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = inactiveStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = activeTrackColor,
                start = Offset(startX, cy),
                end = Offset(thumbX, cy),
                strokeWidth = activeStroke,
                cap = StrokeCap.Round
            )
            if (isDraggingState) {
                drawCircle(
                    color = thumbColor.copy(alpha = 0.22f),
                    radius = 15.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
            }
            drawCircle(
                color = thumbColor,
                radius = 9.5.dp.toPx(),
                center = Offset(thumbX, cy)
            )
        }
    }
}
