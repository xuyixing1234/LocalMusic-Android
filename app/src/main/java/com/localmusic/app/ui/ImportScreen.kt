package com.localmusic.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import com.localmusic.app.data.Repo
import com.localmusic.app.util.Txt
import kotlinx.coroutines.launch

/** 导入页：选文件夹 → 递归扫描新增音乐，也可以直接扫系统媒体库 */
@Composable
fun ImportScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val data by Repo.data.collectAsState()
    val folderUri = data.folderUri
    val folderName = data.folderName
    val scope = rememberCoroutineScope()

    var scanning by remember { mutableStateOf(false) }
    var scanned by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }

    fun startScan(useFolder: Boolean) {
        if (scanning) return
        scope.launch {
            scanning = true
            message = null
            scanned = 0
            val result = if (useFolder) Repo.scanFolder { scanned = it }
            else Repo.scanMediaStore { scanned = it }
            scanning = false
            message = buildString {
                append(if (result.added > 0) "新增 ${result.added} 首" else "没有发现新音乐")
                append("，曲库共 ${result.total} 首")
            }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            val name = runCatching { DocumentFile.fromTreeUri(context, uri)?.name }.getOrNull()
            Repo.rememberFolder(uri, name)
            startScan(true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp)
    ) {
        Text(
            "选择手机里的音乐文件夹，应用会自动扫描其中新增的歌曲，并读取封面与歌手信息。",
            color = TextSub,
            fontSize = 12.5.sp
        )

        Spacer(Modifier.height(16.dp))

        Surface(color = Surface1, shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = Accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("存储文件夹", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = folderName ?: "尚未选择文件夹",
                    color = if (folderName == null) TextSub else TextMain,
                    fontSize = 13.sp
                )
                if (folderUri != null) {
                    Text(
                        text = folderUri,
                        color = Color(0xFF6A6A70),
                        fontSize = 10.sp,
                        maxLines = 2,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row {
                    Button(
                        onClick = { picker.launch(null) },
                        enabled = !scanning,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Accent,
                            contentColor = Color.White
                        )
                    ) {
                        Text(if (folderUri == null) "选择文件夹" else "重新选择", fontSize = 13.sp)
                    }
                    if (folderUri != null) {
                        Spacer(Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { startScan(true) },
                            enabled = !scanning,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("扫描新增", fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Surface(color = Surface1, shape = RoundedCornerShape(16.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = Color(0xFF6FA8FF),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("系统媒体库", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Text(
                    "音乐分散在多个目录时，可直接扫描整机媒体库。",
                    color = TextSub,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { startScan(false) },
                    enabled = !scanning,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("扫描媒体库", fontSize = 13.sp)
                }
            }
        }

        if (scanning) {
            Spacer(Modifier.height(16.dp))
            Column {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = Accent,
                    trackColor = Surface3
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 2.dp,
                        color = Accent
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("正在扫描… 已处理 $scanned 个文件", color = TextSub, fontSize = 12.sp)
                }
            }
        }

        message?.let {
            Spacer(Modifier.height(14.dp))
            Surface(color = Surface2, shape = RoundedCornerShape(10.dp)) {
                Text(
                    it,
                    color = TextMain,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatBox("音乐", data.songs.size.toString(), Modifier.weight(1f))
            StatBox("喜欢", data.songs.count { it.favorite }.toString(), Modifier.weight(1f))
            StatBox("总时长", Txt.formatDuration(data.songs.sumOf { it.durationMs }), Modifier.weight(1f))
        }

        Spacer(Modifier.height(16.dp))
        TextButton(
            onClick = {
                scope.launch {
                    val n = Repo.pruneMissing()
                    message = if (n > 0) "已清理 $n 首失效条目" else "没有失效条目"
                }
            },
            enabled = !scanning
        ) {
            Text("清理已失效的条目", color = TextSub, fontSize = 12.5.sp)
        }

        Text(
            "支持 mp3 / flac / wav / aac / m4a / ogg / opus / wma / ape / aiff / amr 等常见格式；" +
                "扫描只读取文件名、歌手、时长与内嵌封面，不会移动或修改原文件。",
            color = Color(0xFF616166),
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = Surface1, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(label, color = TextSub, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
