package com.localmusic.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localmusic.app.data.Song
import com.localmusic.app.util.Txt

/** 单行高度 64dp：一屏能露出 9~10 首（含顶部搜索栏与底部导航） */
private val ROW_HEIGHT = 64.dp

/** 没有内嵌封面时用的默认封面（暗色渐变 + 音符） */
val DefaultCoverBrush = Brush.linearGradient(
    listOf(Color(0xFF2C3040), Color(0xFF141720))
)

@Composable
fun CoverImage(
    song: Song,
    modifier: Modifier = Modifier,
    corner: Dp = 12.dp,
    iconSize: Dp = 20.dp
) {
    val context = LocalContext.current
    var bitmap by remember(song.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(song.id) {
        bitmap = Covers.load(context, song)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(DefaultCoverBrush),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = song.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/** 一行一首：左封面（圆角方形）右歌名，标题超长省略 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp)
    ) {
        Box {
            CoverImage(song, Modifier.size(46.dp), corner = 12.dp, iconSize = 19.dp)
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(1.dp)
                ) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isCurrent) Accent else TextMain,
                fontSize = 13.5.sp,
                fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOf(song.artist, song.album)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                    .ifBlank { song.folder.ifBlank { "未知歌手" } },
                color = TextSub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        if (song.favorite) {
            Icon(
                Icons.Rounded.Favorite,
                contentDescription = "已喜欢",
                tint = Accent,
                modifier = Modifier.padding(start = 8.dp).size(13.dp)
            )
        }

        Text(
            text = Txt.formatDuration(song.durationMs),
            color = Color(0xFF6A6A70),
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

@Composable
fun SongList(
    songs: List<Song>,
    currentId: String?,
    isPlaying: Boolean,
    onPlay: (Song) -> Unit,
    onLongPress: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp)
    ) {
        items(songs, key = { it.id }) { song ->
            SongRow(
                song = song,
                isCurrent = song.id == currentId,
                isPlaying = isPlaying,
                onClick = { onPlay(song) },
                onLongClick = { onLongPress(song) }
            )
        }
    }
}

/** 底部导航上方的迷你播放条：显示当前歌曲 + 播放/暂停 + 下一首 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiniPlayer(
    song: Song?,
    isPlaying: Boolean,
    progress: Float,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit
) {
    if (song == null) return
    Column(Modifier.fillMaxWidth().background(Surface1)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Surface3)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(Accent)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .combinedClickable(onClick = onOpen, onLongClick = onOpen)
                .padding(start = 12.dp, end = 4.dp)
        ) {
            CoverImage(song, Modifier.size(40.dp), corner = 10.dp, iconSize = 16.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    color = TextMain,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    song.artist.ifBlank { "未知歌手" },
                    color = TextSub,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp)
                )
            }
            IconButton(onClick = onToggle, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = "播放/暂停",
                    tint = TextMain,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Rounded.SkipNext,
                    contentDescription = "下一首",
                    tint = TextMain,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyHint(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Surface3,
                modifier = Modifier.size(52.dp)
            )
            Text(
                text = title,
                color = TextSub,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 14.dp)
            )
            Text(
                text = subtitle,
                color = Color(0xFF616166),
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}
