package com.minhnguyentube.data

import android.content.Context
import org.json.JSONObject
import java.util.Calendar

data class TopSongStat(
    val rank: Int,
    val video: VideoItem,
    val listenedMs: Long,
    val playCount: Int
) {
    fun getFormattedListenTime(): String {
        val totalMinutes = (listenedMs / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0) "${hours} giờ ${minutes} phút" else "$totalMinutes phút"
    }
}

data class TopArtistStat(
    val rank: Int,
    val artistName: String,
    val listenedMs: Long,
    val trackCount: Int,
    val avatarUrl: String
) {
    fun getFormattedListenTime(): String {
        val totalMinutes = (listenedMs / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0) "${hours}g ${minutes}p" else "$totalMinutes phút"
    }
}

data class YearRecapSummary(
    val year: Int,
    val totalListenedMs: Long,
    val totalTracksCount: Int,
    val totalArtistsCount: Int,
    val listenerBadge: String,
    val topSongs: List<TopSongStat>,
    val topArtists: List<TopArtistStat>
) {
    fun getFormattedTotalTime(): String {
        val totalMinutes = totalListenedMs / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0 -> "$hours giờ $minutes phút"
            totalMinutes > 0 -> "$totalMinutes phút"
            else -> "0 phút"
        }
    }
}

object YearRecapManager {

    private const val PREF_NAME = "9tube_storage"
    private const val KEY_RECAP_STATS = "year_recap_stats_2026"

    fun buildYearRecap(context: Context): YearRecapSummary {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val rawStats = prefs.getString(KEY_RECAP_STATS, null)

        val statsMap = mutableMapOf<String, Pair<VideoItem, Pair<Long, Int>>>()

        if (!rawStats.isNullOrBlank()) {
            try {
                val root = JSONObject(rawStats)
                val keys = root.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val obj = root.getJSONObject(id)
                    val video = VideoItem(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        channelName = obj.getString("channelName"),
                        viewsAndTime = obj.optString("viewsAndTime", ""),
                        durationText = obj.optString("durationText", "00:00"),
                        streamUrl = obj.optString("streamUrl", ""),
                        thumbnailUrl = obj.optString("thumbnailUrl", ""),
                        lastPositionMs = obj.optLong("lastTrackedPosMs", 0L),
                        totalDurationMs = obj.optLong("totalDurationMs", 0L)
                    )
                    val accumulatedMs = obj.optLong("accumulatedMs", video.lastPositionMs)
                    val playCount = obj.optInt("playCount", 1).coerceAtLeast(1)
                    statsMap[id] = video to (accumulatedMs to playCount)
                }
            } catch (_: Exception) {
            }
        }

        val watchHistory = WatchHistoryManager.getWatchHistory(context)
        for (item in watchHistory) {
            if (!statsMap.containsKey(item.id)) {
                val fallbackMs = item.lastPositionMs.coerceAtLeast(30_000L)
                statsMap[item.id] = item to (fallbackMs to 1)
            }
        }

        val allEntries = statsMap.values.toList()
        val totalListenedMs = allEntries.sumOf { it.second.first }

        val topSongs = allEntries
            .sortedByDescending { it.second.first }
            .take(10)
            .mapIndexed { index, (video, metrics) ->
                TopSongStat(
                    rank = index + 1,
                    video = video,
                    listenedMs = metrics.first,
                    playCount = metrics.second
                )
            }

        val artistGroups = allEntries.groupBy { it.first.channelName.ifBlank { "Nghệ sĩ khác" } }
        val topArtists = artistGroups.map { (artistName, records) ->
            val artistTotalMs = records.sumOf { it.second.first }
            val coverThumb = records.maxByOrNull { it.second.first }?.first?.thumbnailUrl.orEmpty()
            Triple(artistName, artistTotalMs, records.size to coverThumb)
        }
            .sortedByDescending { it.second }
            .take(5)
            .mapIndexed { index, (name, ms, countAndThumb) ->
                TopArtistStat(
                    rank = index + 1,
                    artistName = name,
                    listenedMs = ms,
                    trackCount = countAndThumb.first,
                    avatarUrl = countAndThumb.second
                )
            }

        val totalHours = totalListenedMs / 3_600_000L
        val badge = when {
            totalHours >= 50 -> "👑 Tín đồ Âm nhạc Đỉnh cao"
            totalHours >= 15 -> "🔥 Người yêu nhạc Bất tận"
            totalHours >= 3 -> "🎧 Gu Âm nhạc Tinh tế"
            else -> "✨ Khởi đầu Hành trình Âm nhạc"
        }

        return YearRecapSummary(
            year = currentYear,
            totalListenedMs = totalListenedMs,
            totalTracksCount = allEntries.size,
            totalArtistsCount = artistGroups.size,
            listenerBadge = badge,
            topSongs = topSongs,
            topArtists = topArtists
        )
    }
}
