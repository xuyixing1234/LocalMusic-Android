package com.localmusic.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * 播放进度 / 音量条：**粗轨道 + 圆形滑块**。
 *
 * 不用 Material 默认的 Slider 了：它的滑块是个又高又厚的胶囊，和 10sp 左右的时间文字
 * 完全不成比例，看起来像个「按钮」而不是进度条上的拖钮。这里自己画：
 * 轨道 8dp 圆头、拖钮就是一个 20dp 的圆，点一下就跳，按住拖着走，松手才真正 seek。
 *
 * [value] 与回调都用 0..1 的比例。
 */
@Composable
fun SeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onFinished: (() -> Unit)? = null,
    activeColor: Color = Accent,
    trackColor: Color = Surface3,
    thumbColor: Color = activeColor
) {
    val thumbPx = with(LocalDensity.current) { 20.dp.toPx() }
    val trackPx = with(LocalDensity.current) { 8.dp.toPx() }
    var width by remember { mutableIntStateOf(0) }

    fun valueAt(x: Float): Float {
        if (width <= 0) return value
        val usable = (width - thumbPx).coerceAtLeast(1f)
        return ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
    }

    Box(
        modifier
            .height(30.dp)
            .onSizeChanged { width = it.width }
            .pointerInput(width) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onValueChange(valueAt(down.position.x))
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        onValueChange(valueAt(change.position.x))
                        change.consume()
                    }
                    onFinished?.invoke()
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = thumbPx / 2f
            val cy = size.height / 2f
            val f = value.coerceIn(0f, 1f)
            val x = r + (size.width - 2 * r) * f

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, cy - trackPx / 2f),
                size = Size(size.width, trackPx),
                cornerRadius = CornerRadius(trackPx / 2f)
            )
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(0f, cy - trackPx / 2f),
                size = Size(x.coerceAtLeast(trackPx / 2f), trackPx),
                cornerRadius = CornerRadius(trackPx / 2f)
            )
            drawCircle(color = thumbColor, radius = r, center = Offset(x, cy))
        }
    }
}
