package com.localmusic.app.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * 全局音乐仓库：元数据存 filesDir/library.json，歌曲本体只保存 URI，不复制不移动。
 */
object Repo {

    private const val FILE_NAME = "library.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var appContext: Context

    private val _data = MutableStateFlow(AppData())
    val data: StateFlow<AppData> = _data.asStateFlow()

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        load()
    }

    // ---------------- 持久化 ----------------

    private fun storeFile(): File = File(appContext.filesDir, FILE_NAME)

    private fun load() {
        runCatching {
            val f = storeFile()
            if (f.exists()) AppData.fromJson(JSONObject(f.readText())) else null
        }.getOrNull()?.let { _data.value = it }
    }

    private fun persist() {
        val snapshot = _data.value
        scope.launch {
            runCatching {
                val tmp = File(appContext.filesDir, "$FILE_NAME.tmp")
                tmp.writeText(snapshot.toJson().toString())
                tmp.renameTo(storeFile())
            }
        }
    }

    private fun update(block: (AppData) -> AppData) {
        _data.value = block(_data.value)
        persist()
    }

    // ---------------- 歌曲 ----------------

    fun song(id: String?): Song? = id?.let { sid -> _data.value.songs.firstOrNull { it.id == sid } }

    fun setSortMode(mode: SortMode) = update { it.copy(sortMode = mode) }

    fun setPlayMode(mode: PlayMode) = update { it.copy(playMode = mode) }

    fun bumpPlayCount(songId: String) = update { d ->
        d.copy(
            songs = d.songs.map {
                if (it.id == songId) it.copy(
                    playCount = it.playCount + 1,
                    lastPlayedAt = System.currentTimeMillis()
                ) else it
            }
        )
    }

    fun toggleFavorite(songId: String) = update { d ->
        d.copy(songs = d.songs.map { if (it.id == songId) it.copy(favorite = !it.favorite) else it })
    }

    fun updateSong(songId: String, block: (Song) -> Song) = update { d ->
        d.copy(songs = d.songs.map { if (it.id == songId) block(it) else it })
    }

    fun deleteSong(songId: String) = update { d ->
        d.copy(songs = d.songs.filterNot { it.id == songId })
    }

    // ---------------- 扫描 ----------------

    data class ScanResult(val added: Int, val total: Int, val missing: Int = 0)

    fun rememberFolder(treeUri: Uri, name: String?) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        update { it.copy(folderUri = treeUri.toString(), folderName = name) }
    }

    /** 扫描已选中的文件夹（递归子目录），只新增库中没有的歌曲 */
    suspend fun scanFolder(onProgress: (Int) -> Unit = {}): ScanResult = withContext(Dispatchers.IO) {
        val uriStr = _data.value.folderUri ?: return@withContext ScanResult(0, _data.value.songs.size)
        val tree = DocumentFile.fromTreeUri(appContext, Uri.parse(uriStr))
            ?: return@withContext ScanResult(0, _data.value.songs.size)

        val files = mutableListOf<Pair<DocumentFile, String>>()
        collectAudio(tree, tree.name ?: "存储文件夹", files, 0)

        onProgress(0)
        val existing = _data.value.songs.associateBy { it.id }
        val found = mutableListOf<Song>()
        var i = 0
        for ((doc, folderName) in files) {
            if (!existing.containsKey(doc.uri.toString())) found.add(buildSong(doc, folderName))
            i++
            if (i % 10 == 0) onProgress(i)
        }

        val foundIds = files.map { it.first.uri.toString() }.toSet()
        val missing = _data.value.songs.count { it.uri.startsWith(uriStr) && it.id !in foundIds }

        if (found.isNotEmpty()) update { d -> d.copy(songs = d.songs + found) }
        onProgress(i)
        ScanResult(found.size, _data.value.songs.size, missing)
    }

    private fun collectAudio(
        dir: DocumentFile,
        folderName: String,
        out: MutableList<Pair<DocumentFile, String>>,
        depth: Int
    ) {
        if (depth > 12) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (child.isDirectory) {
                collectAudio(child, child.name ?: folderName, out, depth + 1)
            } else if (isAudioFile(child)) {
                out.add(child to folderName)
            }
        }
    }

    private fun isAudioFile(doc: DocumentFile): Boolean {
        val mime = doc.type?.lowercase().orEmpty()
        if (mime.startsWith("audio/")) return true
        val ext = doc.name?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext in AUDIO_EXT
    }

    /** 扫描系统媒体库里的所有音频 */
    suspend fun scanMediaStore(onProgress: (Int) -> Unit = {}): ScanResult = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.RELATIVE_PATH
        )
        val found = mutableListOf<Song>()
        runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val modCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val addCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val pathCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
                var i = 0
                while (c.moveToNext()) {
                    val mid = c.getLong(idCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mid
                    )
                    val display = c.getString(nameCol) ?: c.getString(titleCol) ?: continue
                    val title = c.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: display.substringBeforeLast('.')
                    found.add(
                        Song(
                            id = uri.toString(),
                            uri = uri.toString(),
                            title = title,
                            artist = c.getString(artistCol)?.takeIf { it != "<unknown>" } ?: "",
                            album = c.getString(albumCol)?.takeIf { it != "<unknown>" } ?: "",
                            durationMs = c.getLong(durCol),
                            sizeBytes = c.getLong(sizeCol),
                            addedAt = c.getLong(addCol) * 1000L,
                            modifiedAt = c.getLong(modCol) * 1000L,
                            folder = (c.getString(pathCol) ?: "").trim('/').substringAfterLast('/')
                        )
                    )
                    i++
                    if (i % 20 == 0) onProgress(i)
                }
            }
        }
        val existing = _data.value.songs.map { it.id }.toSet()
        val newOnes = found.filter { it.id !in existing }
        if (newOnes.isNotEmpty()) update { d -> d.copy(songs = d.songs + newOnes) }
        onProgress(found.size)
        ScanResult(newOnes.size, _data.value.songs.size)
    }

    private fun buildSong(doc: DocumentFile, folderName: String): Song {
        val name = doc.name ?: "未命名"
        var artist = ""
        var album = ""
        var duration = 0L
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(appContext, doc.uri)
            artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST) ?: ""
            album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: ""
            duration = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            // 少数容器解析失败时仍保留条目，播放时由 ExoPlayer 兜底
        } finally {
            runCatching { mmr.release() }
        }
        return Song(
            id = doc.uri.toString(),
            uri = doc.uri.toString(),
            title = name.substringBeforeLast('.'),
            artist = artist,
            album = album,
            durationMs = duration,
            sizeBytes = runCatching { doc.length() }.getOrDefault(0L),
            addedAt = System.currentTimeMillis(),
            modifiedAt = runCatching { doc.lastModified() }.getOrDefault(0L),
            folder = folderName
        )
    }

    /** 清理已经打不开的条目 */
    fun removeMissing(ids: Collection<String>) = update { d ->
        d.copy(songs = d.songs.filterNot { it.id in ids })
    }

    suspend fun pruneMissing(): Int = withContext(Dispatchers.IO) {
        val gone = _data.value.songs.filter { s ->
            val ok = runCatching {
                appContext.contentResolver.openFileDescriptor(Uri.parse(s.uri), "r")?.use { true } ?: false
            }.getOrDefault(false)
            !ok
        }
        if (gone.isNotEmpty()) removeMissing(gone.map { it.id })
        gone.size
    }

    /** 常见音频格式；MIME 缺失时按后缀兜底 */
    val AUDIO_EXT = setOf(
        "mp3", "flac", "wav", "aac", "m4a", "m4b", "m4r", "ogg", "oga", "opus",
        "wma", "ape", "alac", "aiff", "aif", "mid", "midi", "amr", "mka",
        "ac3", "dsf", "dff", "mp2", "mpga", "ra", "caf", "tak", "wv"
    )
}
