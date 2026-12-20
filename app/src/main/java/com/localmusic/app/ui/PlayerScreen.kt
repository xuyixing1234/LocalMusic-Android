package com.localmusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localmusic.app.data.PlayMode
import com.localmusic.app.data.Song
import com.localmusic.app.util.Txt

/**
 * 全屏播放页：大封面 + 歌名 + 进度条 + 倍速 / 音量 / 上一首 / 下一首 / 播放暂停 / 播放模式 / 喜欢。
 */
@Composable
fun PlayerScreen(
    song: Song,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    volume: Float,
    playMode: PlayMode,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSpeed: (Float) -> Unit,
    onVolume: (Float) -> Unit,
    onCyclePlayMode: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val progress = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        // 顶部
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "收起",
                    tint = TextMain,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "正在播放",
                color = TextSub,
                fontSize = 12.sp
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (song.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "喜欢",
                    tint = if (song.favorite) Accent else TextSub,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // 封面
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .aspectRatio(1f)
        ) {
            CoverImage(
                song = song,
                modifier = Modifier.fillMaxSize(),
                corner = 24.dp,
                iconSize = 64.dp
            )
        }

        Spacer(Modifier.height(28.dp))

        // 歌名 / 歌手
        Text(
            text = song.title,
            color = TextMain,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · ")
                .ifBlank { "未知歌手" },
            color = TextSub,
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
        )

        Spacer(Modifier.height(22.dp))

        // 进度条：粗轨道 + 圆形滑块
        SeekBar(
            value = shown,
            onValueChange = {
                dragging = true
                dragValue = it
            },
            onFinished = {
                dragging = false
                onSeek((dragValue * durationMs).toLong())
            },
            activeColor = Accent,
            trackColor = Surface3,
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Text(
                Txt.formatDuration(if (dragging) (dragValue * durationMs).toLong() else positionMs),
                color = TextSub,
                fontSize = 10.5.sp
            )
            Spacer(Modifier.weight(1f))
            Text(Txt.formatDuration(durationMs), color = Color(0xFF5C5C62), fontSize = 10.5.sp)
        }

        Spacer(Modifier.height(14.dp))

        // 主控制区
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            PlayModeButton(playMode, onCyclePlayMode)
            IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.SkipPrevious,
                    contentDescription = "上一首",
                    tint = TextMain,
                    modifier = Modifier.size(32.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Accent)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "播放/暂停",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "下一首",
                    tint = TextMain,
                    modifier = Modifier.size(32.dp)
                )
            }
            SpeedButton(speed, onSpeed)
        }

        Spacer(Modifier.height(18.dp))

        // 音量
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        ) {
            Icon(
                Icons.Rounded.VolumeUp,
                contentDescription = "音量",
                tint = TextSub,
                modifier = Modifier.size(17.dp)
            )
            SeekBar(
                value = volume,
                onValueChange = onVolume,
                activeColor = TextSub,
                trackColor = Surface3,
                thumbColor = TextMain,
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            )
        }

        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun PlayModeButton(mode: PlayMode, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = when (mode) {
                PlayMode.SEQUENCE -> Icons.Rounded.PlaylistPlay
                PlayMode.RANDOM -> Icons.Rounded.Shuffle
                PlayMode.LOOP -> Icons.Rounded.Repeat
                PlayMode.SINGLE -> Icons.Rounded.RepeatOne
            },
            contentDescription = mode.label,
            tint = Accent,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = mode.label.take(2),
            color = TextSub,
            fontSize = 9.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun SpeedButton(speed: Float, onSpeed: (Float) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    Box {
        Text(
            text = if (speed == speed.toInt().toFloat()) "${speed.toInt()}.0x" else "${speed}x",
            color = TextMain,
            fontSize = 11.5.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(Surface2)
                .clickable { expanded = true }
                .padding(horizontal = 8.dp, vertical = 5.dp)
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { s ->
                DropdownMenuItem(
                    text = { Text("${s}x", fontSize = 13.sp) },
                    onClick = {
                        expanded = false
                        onSpeed(s)
                    }
                )
            }
        }
    }
}
