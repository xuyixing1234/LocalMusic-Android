package com.localmusic.app.util

import com.localmusic.app.data.Song
import com.localmusic.app.data.SortMode
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 排序与检索规则。
 *
 * 默认顺序：首字汉字按拼音、英文按 a-z → 标题越短越靠前 → 同名按末尾数字（第2首、第10首）。
 * 检索：搜索词里的每个字、数字、符号、字母分别命中计分，含字量高的排前面。
 */
object Txt {

    private val collator: Collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE).apply {
        strength = Collator.PRIMARY
    }

    private val trailingNumber = Regex("(\\d+)\\s*$")

    private fun firstChar(title: String): String = title.trim().take(1).ifEmpty { " " }

    private fun tailNumber(title: String): Long =
        trailingNumber.find(title)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: -1L

    val defaultComparator: Comparator<Song> = Comparator { a, b ->
        var r = collator.compare(firstChar(a.title), firstChar(b.title))
        if (r == 0) r = a.title.trim().length.compareTo(b.title.trim().length)
        if (r == 0) r = tailNumber(a.title).compareTo(tailNumber(b.title))
        if (r == 0) r = collator.compare(a.title, b.title)
        if (r == 0) r = a.id.compareTo(b.id)
        r
    }

    fun sortSongs(list: List<Song>, mode: SortMode): List<Song> = when (mode) {
        SortMode.DEFAULT -> list.sortedWith(defaultComparator)
        SortMode.RECENT -> list.sortedWith(
            compareByDescending<Song> { it.modifiedAt }.thenByDescending { it.addedAt }
                .then(defaultComparator)
        )
        SortMode.DURATION -> list.sortedWith(
            compareByDescending<Song> { it.durationMs }.then(defaultComparator)
        )
        SortMode.PLAY_COUNT -> list.sortedWith(
            compareByDescending<Song> { it.playCount }.then(defaultComparator)
        )
    }

    /** 命中计分：标题 + 歌手 + 专辑 里出现搜索字符的次数，整词命中额外加权 */
    fun searchScore(song: Song, query: String): Int {
        val q = query.trim()
        if (q.isEmpty()) return 1
        val hay = "${song.title} ${song.artist} ${song.album}".lowercase()
        val needle = q.lowercase()
        var score = 0
        var counted = 0
        for (ch in needle) {
            if (ch.isWhitespace()) continue
            counted++
            score += hay.count { it == ch }
        }
        if (counted == 0) return 1
        if (hay.contains(needle)) score += 10
        if (hay.startsWith(needle)) score += 6
        return score
    }

    fun search(list: List<Song>, query: String): List<Song> {
        if (query.isBlank()) return list
        return list
            .map { it to searchScore(it, query) }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<Song, Int>> { it.second }.thenComparator { a, b ->
                    defaultComparator.compare(a.first, b.first)
                }
            )
            .map { it.first }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0) return "--:--"
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatSize(bytes: Long): String = when {
        bytes <= 0 -> "-"
        bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", bytes / 1024.0 / 1024 / 1024)
        bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024)
        else -> String.format(Locale.US, "%d KB", bytes / 1024)
    }

    fun formatTime(ts: Long): String {
        if (ts <= 0) return ""
        val diff = System.currentTimeMillis() - ts
        return when {
            diff < 60_000 -> "刚刚"
            diff < 3_600_000 -> "${diff / 60_000} 分钟前"
            diff < 86_400_000 -> "${diff / 3_600_000} 小时前"
            diff < 7 * 86_400_000L -> "${diff / 86_400_000} 天前"
            else -> SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(ts))
        }
    }
}
