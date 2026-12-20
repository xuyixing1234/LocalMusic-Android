package com.localmusic.app

import android.Manifest
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.localmusic.app.data.Repo
import com.localmusic.app.data.Song
import com.localmusic.app.player.PlayerHub
import com.localmusic.app.ui.Accent
import com.localmusic.app.ui.Bg
import com.localmusic.app.ui.EmptyHint
import com.localmusic.app.ui.HomeTopBar
import com.localmusic.app.ui.ImportScreen
import com.localmusic.app.ui.LocalMusicTheme
import com.localmusic.app.ui.MiniPlayer
import com.localmusic.app.ui.PlayerScreen
import com.localmusic.app.ui.SongList
import com.localmusic.app.ui.Surface1
import com.localmusic.app.ui.TextMain
import com.localmusic.app.ui.TextSub
import com.localmusic.app.util.Txt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repo.init(applicationContext)
        PlayerHub.init(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))

        setContent {
            LocalMusicTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
                    App()
                }
            }
        }
    }
}

@Composable
private fun App() {
    val data by Repo.data.collectAsState()
    val currentId by PlayerHub.currentId.collectAsState()
    val isPlaying by PlayerHub.isPlaying.collectAsState()
    val position by PlayerHub.position.collectAsState()
    val duration by PlayerHub.duration.collectAsState()
    val speed by PlayerHub.speed.collectAsState()
    val volume by PlayerHub.volume.collectAsState()

    var tab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var manageSong by remember { mutableStateOf<Song?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }
    LaunchedEffect(Unit) {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // 13+ 播放通知需要单独授权，否则前台服务在跑但看不到控制条
            arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms)
    }

    val all = remember(data.songs, data.sortMode, query) {
        val sorted = Txt.sortSongs(data.songs, data.sortMode)
        if (query.isBlank()) sorted else Txt.search(sorted, query)
    }
    val favorites = remember(data.songs, data.sortMode, query) {
        val only = Txt.sortSongs(data.songs.filter { it.favorite }, data.sortMode)
        if (query.isBlank()) only else Txt.search(only, query)
    }

    val currentSong = data.songs.firstOrNull { it.id == currentId }
    val progress = if (duration > 0) position.toFloat() / duration else 0f

    val openSong: (Song) -> Unit = { song ->
        val queue = (if (tab == 2) favorites else all).map { it.id }
        PlayerHub.play(song.id, queue)
        playerOpen = true
    }

    if (playerOpen && currentSong != null) {
        BackHandler { playerOpen = false }
        PlayerScreen(
            song = currentSong,
            isPlaying = isPlaying,
            positionMs = position,
            durationMs = duration,
            speed = speed,
            volume = volume,
            playMode = data.playMode,
            onBack = { playerOpen = false },
            onToggle = { PlayerHub.toggle() },
            onPrev = { PlayerHub.prev() },
            onNext = { PlayerHub.next() },
            onSeek = { PlayerHub.seekTo(it) },
            onSpeed = { PlayerHub.setSpeed(it) },
            onVolume = { PlayerHub.setVolume(it) },
            onCyclePlayMode = { Repo.setPlayMode(data.playMode.next()) },
            onToggleFavorite = { Repo.toggleFavorite(currentSong.id) }
        )
    } else {
        Scaffold(
            containerColor = Bg,
            topBar = {
                Column(Modifier.statusBarsPadding()) {
                    if (tab == 0) {
                        HomeTopBar(
                            title = "本地音乐",
                            count = all.size,
                            query = query,
                            onQueryChange = { query = it },
                            sortMode = data.sortMode,
                            onSortModeChange = { Repo.setSortMode(it) }
                        )
                    } else {
                        SimpleTopBar(if (tab == 1) "导入" else "喜欢")
                    }
                }
            },
            bottomBar = {
                Column {
                    MiniPlayer(
                        song = currentSong,
                        isPlaying = isPlaying,
                        progress = progress,
                        onOpen = { playerOpen = true },
                        onToggle = { PlayerHub.toggle() },
                        onNext = { PlayerHub.next() }
                    )
                    BottomTabBar(selected = tab, onSelect = { tab = it })
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    0 -> if (all.isEmpty()) {
                        EmptyHint(
                            title = if (query.isBlank()) "还没有音乐" else "没有匹配的音乐",
                            subtitle = "去「导入」页选择一个音乐文件夹开始扫描"
                        )
                    } else {
                        SongList(
                            songs = all,
                            currentId = currentId,
                            isPlaying = isPlaying,
                            onPlay = openSong,
                            onLongPress = { manageSong = it }
                        )
                    }

                    1 -> ImportScreen()

                    else -> if (favorites.isEmpty()) {
                        EmptyHint("还没有喜欢的音乐", "播放页点右上角爱心，或长按列表里的歌曲")
                    } else {
                        SongList(
                            songs = favorites,
                            currentId = currentId,
                            isPlaying = isPlaying,
                            onPlay = openSong,
                            onLongPress = { manageSong = it }
                        )
                    }
                }
            }
        }
    }

    manageSong?.let { song ->
        AlertDialog(
            onDismissRequest = { manageSong = null },
            title = { Text(song.title, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Text(
                    "${song.artist.ifBlank { "未知歌手" }} · ${Txt.formatDuration(song.durationMs)}\n" +
                        "已收听 ${song.playCount} 次" +
                        if (song.folder.isNotBlank()) " · ${song.folder}" else "",
                    fontSize = 12.5.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Repo.toggleFavorite(song.id)
                    manageSong = null
                }) { Text(if (song.favorite) "取消喜欢" else "喜欢") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        Repo.deleteSong(song.id)
                        manageSong = null
                    }) { Text("移除", color = Accent) }
                    TextButton(onClick = { manageSong = null }) { Text("取消") }
                }
            }
        )
    }
}

@Composable
private fun SimpleTopBar(title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .background(Bg)
            .padding(horizontal = 16.dp)
    ) {
        Text(title, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BottomTabBar(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Surface1)
            .navigationBarsPadding()
            .height(54.dp)
    ) {
        TabItem(0, "音乐", Icons.Rounded.LibraryMusic, selected, onSelect, Modifier.weight(1f))
        TabItem(1, "导入", Icons.Rounded.Download, selected, onSelect, Modifier.weight(1f))
        TabItem(2, "喜欢", Icons.Rounded.Favorite, selected, onSelect, Modifier.weight(1f))
    }
}

@Composable
private fun TabItem(
    index: Int,
    label: String,
    icon: ImageVector,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = selected == index
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .clickable { onSelect(index) }
    ) {
        Spacer(Modifier.height(8.dp))
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) Accent else TextSub,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = if (active) Accent else TextSub,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
        )
        if (active) {
            Box(
                Modifier
                    .padding(top = 3.dp)
                    .size(width = 14.dp, height = 2.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Accent)
            )
        }
    }
}
