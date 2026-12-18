package com.yibi.ledger.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.yibi.ledger.ui.theme.LedgerTheme

/**
 * Paper-and-ink slider: 4dp track with a 22dp circle thumb (card fill + cinnabar ring).
 * Supports tap, drag, and accessibility SetProgress actions.
 */
@Composable
fun LedgerSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnFinished by rememberUpdatedState(onValueChangeFinished)
    val currentValue by rememberUpdatedState(value)
    val range = (valueRange.endInclusive - valueRange.start).takeIf { it > 0f } ?: 1f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(currentValue, valueRange)
                setProgress { target ->
                    val clamped = target.coerceIn(valueRange.start, valueRange.endInclusive)
                    currentOnValueChange(clamped)
                    currentOnFinished()
                    true
                }
            }
            .pointerInput(valueRange) {
                val horizontalInset = 14.dp.toPx()
                fun valueAt(x: Float): Float {
                    val usable = (size.width - horizontalInset * 2).coerceAtLeast(1f)
                    val fraction = ((x - horizontalInset) / usable).coerceIn(0f, 1f)
                    return valueRange.start + fraction * range
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    currentOnValueChange(valueAt(down.position.x))
                    down.consume()
                    drag(down.id) { change ->
                        currentOnValueChange(valueAt(change.position.x))
                        change.consume()
                    }
                    currentOnFinished()
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(48.dp)) {
            val inset = 14.dp.toPx()
            val trackHeight = 4.dp.toPx()
            val centerY = size.height / 2f
            val usable = (size.width - inset * 2).coerceAtLeast(1f)
            val fraction = ((value - valueRange.start) / range).coerceIn(0f, 1f)
            val thumbX = inset + usable * fraction
            // inactive track
            drawRoundRect(
                color = colors.rule,
                topLeft = Offset(inset, centerY - trackHeight / 2f),
                size = Size(usable, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
            )
            // active track
            if (thumbX > inset) {
                drawRoundRect(
                    color = colors.cinnabar,
                    topLeft = Offset(inset, centerY - trackHeight / 2f),
                    size = Size(thumbX - inset, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
                )
            }
            // thumb
            val thumbRadius = 11.dp.toPx()
            drawCircle(
                color = colors.card,
                radius = thumbRadius,
                center = Offset(thumbX, centerY),
            )
            drawCircle(
                color = colors.cinnabar,
                radius = thumbRadius,
                center = Offset(thumbX, centerY),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}