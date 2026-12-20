package com.localmusic.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import com.localmusic.app.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 读取音频内嵌封面（ID3 / FLAC picture 等），取不到时由 UI 画默认封面 */
object Covers {

    private const val TARGET = 512

    private val cache = object : LruCache<String, Bitmap>(40 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun invalidate(songId: String) = cache.remove(songId)

    suspend fun load(context: Context, song: Song): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(song.id)?.let { return@withContext it }
        val bitmap = runCatching {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, android.net.Uri.parse(song.uri))
                mmr.embeddedPicture?.let { bytes ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            } finally {
                runCatching { mmr.release() }
            }
        }.getOrNull()
        val scaled = bitmap?.let { scale(it) }
        scaled?.let { cache.put(song.id, it) }
        scaled
    }

    private fun scale(src: Bitmap): Bitmap {
        val w = src.width
        if (w <= TARGET) return src
        val h = (src.height.toFloat() * TARGET / w).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, TARGET, h, true)
    }
}
