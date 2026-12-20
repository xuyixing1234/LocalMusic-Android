package com.localmusic.app.data

import org.json.JSONArray
import org.json.JSONObject

/** 一首本地音乐（元数据 + 用户偏好，持久化在应用私有目录） */
data class Song(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val addedAt: Long = 0L,
    val modifiedAt: Long = 0L,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val favorite: Boolean = false,
    val folder: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("uri", uri); put("title", title)
        put("artist", artist); put("album", album)
        put("durationMs", durationMs); put("sizeBytes", sizeBytes)
        put("addedAt", addedAt); put("modifiedAt", modifiedAt)
        put("playCount", playCount); put("lastPlayedAt", lastPlayedAt)
        put("favorite", favorite); put("folder", folder)
    }

    companion object {
        fun fromJson(o: JSONObject) = Song(
            id = o.optString("id"),
            uri = o.optString("uri"),
            title = o.optString("title"),
            artist = o.optString("artist"),
            album = o.optString("album"),
            durationMs = o.optLong("durationMs"),
            sizeBytes = o.optLong("sizeBytes"),
            addedAt = o.optLong("addedAt"),
            modifiedAt = o.optLong("modifiedAt"),
            playCount = o.optInt("playCount"),
            lastPlayedAt = o.optLong("lastPlayedAt"),
            favorite = o.optBoolean("favorite"),
            folder = o.optString("folder")
        )
    }
}

/** 首页排序方式 */
enum class SortMode(val label: String) {
    DEFAULT("默认顺序"),
    RECENT("最近更新"),
    DURATION("歌曲时长"),
    PLAY_COUNT("收听次数")
}

/** 播放模式 */
enum class PlayMode(val label: String) {
    SEQUENCE("顺序播放"),
    RANDOM("随机播放"),
    LOOP("循环播放"),
    SINGLE("单曲循环");

    fun next(): PlayMode = when (this) {
        SEQUENCE -> RANDOM
        RANDOM -> LOOP
        LOOP -> SINGLE
        SINGLE -> SEQUENCE
    }
}

data class AppData(
    val songs: List<Song> = emptyList(),
    val folderUri: String? = null,
    val folderName: String? = null,
    val sortMode: SortMode = SortMode.DEFAULT,
    val playMode: PlayMode = PlayMode.SEQUENCE
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("songs", JSONArray().apply { songs.forEach { put(it.toJson()) } })
        put("folderUri", folderUri ?: JSONObject.NULL)
        put("folderName", folderName ?: JSONObject.NULL)
        put("sortMode", sortMode.name)
        put("playMode", playMode.name)
    }

    companion object {
        fun fromJson(o: JSONObject): AppData {
            val songs = mutableListOf<Song>()
            o.optJSONArray("songs")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { songs.add(Song.fromJson(it)) }
                }
            }
            return AppData(
                songs = songs,
                folderUri = if (o.isNull("folderUri")) null else o.optString("folderUri"),
                folderName = if (o.isNull("folderName")) null else o.optString("folderName"),
                sortMode = runCatching { SortMode.valueOf(o.optString("sortMode")) }
                    .getOrDefault(SortMode.DEFAULT),
                playMode = runCatching { PlayMode.valueOf(o.optString("playMode")) }
                    .getOrDefault(PlayMode.SEQUENCE)
            )
        }
    }
}
