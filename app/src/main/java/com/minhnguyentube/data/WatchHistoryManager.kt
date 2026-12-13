package com.minhnguyentube.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class VideoItem(
    val id: String,
    val title: String,
    val channelName: String,
    val viewsAndTime: String,
    val durationText: String,
    val streamUrl: String,
    val thumbnailUrl: String,
    val lastPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L
) {
    fun getRemainingMinutesText(): String {
        if (totalDurationMs <= 0L) return ""
        val remainingMin = ((totalDurationMs - lastPositionMs).coerceAtLeast(0L) / 60000L) + 1
        return "còn $remainingMin phút"
    }

    fun getProgressPercent(): Int {
        if (totalDurationMs <= 0L) return 0
        return ((lastPositionMs * 100) / totalDurationMs).toInt().coerceIn(0, 100)
    }
}

data class UserPlaylist(
    val id: String,
    val name: String,
    val videos: MutableList<VideoItem> = mutableListOf()
)

object WatchHistoryManager {
    private const val PREF_NAME = "9tube_storage"
    private const val KEY_HISTORY = "watch_history"
    private const val KEY_SKIP_AUTO_RESUME = "skip_auto_resume_popup"
    private const val KEY_PLAYLISTS = "user_playlists"
    private const val KEY_RECAP_STATS = "year_recap_stats_2026"

    fun saveWatchProgress(context: Context, video: VideoItem, positionMs: Long, durationMs: Long) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val list = getWatchHistory(context).toMutableList()
        list.removeAll { it.id == video.id }
        val updatedVideo = video.copy(lastPositionMs = positionMs, totalDurationMs = durationMs)
        list.add(0, updatedVideo)

        val array = JSONArray()
        list.take(20).forEach { item ->
            array.put(videoItemToJson(item))
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()

        recordListeningDelta(context, updatedVideo, positionMs)
    }

    private fun recordListeningDelta(context: Context, video: VideoItem, currentPositionMs: Long) {
        if (currentPositionMs <= 2000L) return
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val root = try {
            JSONObject(prefs.getString(KEY_RECAP_STATS, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }

        val existing = root.optJSONObject(video.id)
        val prevTrackedPos = existing?.optLong("lastTrackedPosMs", 0L) ?: 0L
        val prevAccumulatedMs = existing?.optLong("accumulatedMs", 0L) ?: 0L
        val prevPlayCount = existing?.optInt("playCount", 0) ?: 0

        val isReplay = currentPositionMs < prevTrackedPos
        val deltaMs = if (isReplay) currentPositionMs else (currentPositionMs - prevTrackedPos).coerceAtLeast(0L)
        val nextPlayCount = if (existing == null || isReplay) prevPlayCount + 1 else prevPlayCount

        val updatedObj = JSONObject().apply {
            put("id", video.id)
            put("title", video.title)
            put("channelName", video.channelName)
            put("viewsAndTime", video.viewsAndTime)
            put("durationText", video.durationText)
            put("streamUrl", video.streamUrl)
            put("thumbnailUrl", video.thumbnailUrl)
            put("totalDurationMs", video.totalDurationMs)
            put("lastTrackedPosMs", currentPositionMs)
            put("accumulatedMs", prevAccumulatedMs + deltaMs)
            put("playCount", nextPlayCount)
        }

        root.put(video.id, updatedObj)
        prefs.edit().putString(KEY_RECAP_STATS, root.toString()).apply()
    }

    fun getWatchHistory(context: Context): List<VideoItem> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        val array = JSONArray(raw)
        return List(array.length()) { i ->
            jsonToVideoItem(array.getJSONObject(i))
        }
    }

    fun getLastUnfinishedVideo(context: Context): VideoItem? {
        return getWatchHistory(context).firstOrNull {
            it.lastPositionMs > 5000L && (it.totalDurationMs == 0L || it.getProgressPercent() < 95)
        }
    }

    fun shouldShowAutoResumePopup(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return !prefs.getBoolean(KEY_SKIP_AUTO_RESUME, false) && getLastUnfinishedVideo(context) != null
    }

    fun setSkipAutoResumePopup(context: Context, skip: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SKIP_AUTO_RESUME, skip).apply()
    }

    fun createPlaylist(context: Context, name: String, initialVideo: VideoItem? = null): UserPlaylist {
        val playlists = getPlaylists(context).toMutableList()
        val initialVideos = if (initialVideo != null) mutableListOf(initialVideo) else mutableListOf()
        val newPlaylist = UserPlaylist(
            id = System.currentTimeMillis().toString(),
            name = name,
            videos = initialVideos
        )
        playlists.add(newPlaylist)
        savePlaylists(context, playlists)
        return newPlaylist
    }

    fun getPlaylists(context: Context): List<UserPlaylist> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        val array = JSONArray(raw)
        return List(array.length()) { i ->
            val obj = array.getJSONObject(i)
            val videosJson = obj.optJSONArray("videos") ?: JSONArray()
            val videoList = MutableList(videosJson.length()) { j ->
                jsonToVideoItem(videosJson.getJSONObject(j))
            }
            UserPlaylist(
                id = obj.getString("id"),
                name = obj.getString("name"),
                videos = videoList
            )
        }
    }

    fun setVideoInPlaylist(context: Context, playlistId: String, video: VideoItem, shouldInclude: Boolean) {
        val playlists = getPlaylists(context).toMutableList()
        val target = playlists.firstOrNull { it.id == playlistId } ?: return

        target.videos.removeAll { it.id == video.id }
        if (shouldInclude) {
            target.videos.add(0, video)
        }
        savePlaylists(context, playlists)
    }

    fun deletePlaylist(context: Context, playlistId: String) {
        val playlists = getPlaylists(context).toMutableList()
        playlists.removeAll { it.id == playlistId }
        savePlaylists(context, playlists)
    }

    private fun savePlaylists(context: Context, playlists: List<UserPlaylist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val videosArray = JSONArray()
            playlist.videos.forEach { video ->
                videosArray.put(videoItemToJson(video))
            }
            array.put(JSONObject().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("videos", videosArray)
            })
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    private fun videoItemToJson(item: VideoItem): JSONObject {
        return JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("channelName", item.channelName)
            put("viewsAndTime", item.viewsAndTime)
            put("durationText", item.durationText)
            put("streamUrl", item.streamUrl)
            put("thumbnailUrl", item.thumbnailUrl)
            put("lastPositionMs", item.lastPositionMs)
            put("totalDurationMs", item.totalDurationMs)
        }
    }

    private fun jsonToVideoItem(obj: JSONObject): VideoItem {
        return VideoItem(
            id = obj.getString("id"),
            title = obj.getString("title"),
            channelName = obj.getString("channelName"),
            viewsAndTime = obj.getString("viewsAndTime"),
            durationText = obj.getString("durationText"),
            streamUrl = obj.getString("streamUrl"),
            thumbnailUrl = obj.getString("thumbnailUrl"),
            lastPositionMs = obj.optLong("lastPositionMs", 0L),
            totalDurationMs = obj.optLong("totalDurationMs", 0L)
        )
    }
}
