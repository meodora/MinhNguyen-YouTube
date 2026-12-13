package com.minhnguyentube.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

object VideoRepository {

    private const val YOUTUBE_API_KEY = "YOUR_YOUTUBE_DATA_API_V3_KEY"
    private const val YOUTUBE_BASE_URL = "https://www.googleapis.com/youtube/v3"
    private const val STREAM_RESOLVER_BASE_URL = "https://your-stream-backend.example.com/streams"

    private const val PREF_SEARCH_STORAGE = "9tube_storage"
    private const val KEY_RECENT_SEARCHES = "recent_search_queries"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val resolvedStreamCache = mutableMapOf<String, String>()

    suspend fun fetchVietnamMusicChart(maxResults: Int = 20): List<VideoItem> =
        withContext(Dispatchers.IO) {
            val url = "$YOUTUBE_BASE_URL/videos".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet,contentDetails,statistics")
                .addQueryParameter("chart", "mostPopular")
                .addQueryParameter("regionCode", "VN")
                .addQueryParameter("videoCategoryId", "10")
                .addQueryParameter("maxResults", maxResults.toString())
                .addQueryParameter("key", YOUTUBE_API_KEY)
                .build()

            val responseBody = executeGetRequest(url.toString()) ?: return@withContext emptyList()
            parseVideoListResponse(responseBody)
        }

    suspend fun fetchVietnamTrending(maxResults: Int = 15): List<VideoItem> =
        withContext(Dispatchers.IO) {
            val url = "$YOUTUBE_BASE_URL/videos".toHttpUrl().newBuilder()
                .addQueryParameter("part", "snippet,contentDetails,statistics")
                .addQueryParameter("chart", "mostPopular")
                .addQueryParameter("regionCode", "VN")
                .addQueryParameter("maxResults", maxResults.toString())
                .addQueryParameter("key", YOUTUBE_API_KEY)
                .build()

            val responseBody = executeGetRequest(url.toString()) ?: return@withContext emptyList()
            parseVideoListResponse(responseBody)
        }

    suspend fun searchVideos(
        query: String,
        filterType: String = "all",
        maxResults: Int = 20
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()

        val apiType = when (filterType) {
            "channel" -> "channel"
            "playlist" -> "playlist"
            else -> "video"
        }

        val searchUrl = "$YOUTUBE_BASE_URL/search".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("q", query)
            .addQueryParameter("type", apiType)
            .addQueryParameter("regionCode", "VN")
            .addQueryParameter("relevanceLanguage", "vi")
            .addQueryParameter("maxResults", maxResults.toString())
            .addQueryParameter("key", YOUTUBE_API_KEY)
            .build()

        val searchRaw = executeGetRequest(searchUrl.toString()) ?: return@withContext emptyList()
        val searchJson = JSONObject(searchRaw)
        val items = searchJson.optJSONArray("items") ?: return@withContext emptyList()

        if (apiType != "video") {
            return@withContext List(items.length()) { index ->
                val item = items.getJSONObject(index)
                val idObj = item.getJSONObject("id")
                val snippet = item.getJSONObject("snippet")
                val itemId = idObj.optString("channelId").ifBlank { idObj.optString("playlistId") }
                val badge = if (apiType == "channel") "KÊNH" else "PLAYLIST"

                VideoItem(
                    id = itemId,
                    title = snippet.optString("title"),
                    channelName = snippet.optString("channelTitle"),
                    viewsAndTime = if (apiType == "channel") "Kênh chính thức" else "Danh sách phát",
                    durationText = badge,
                    streamUrl = "",
                    thumbnailUrl = extractBestThumbnail(snippet.optJSONObject("thumbnails"))
                )
            }
        }

        val videoIds = mutableListOf<String>()
        for (i in 0 until items.length()) {
            val id = items.getJSONObject(i).optJSONObject("id")?.optString("videoId").orEmpty()
            if (id.isNotBlank()) videoIds.add(id)
        }
        if (videoIds.isEmpty()) return@withContext emptyList()

        val detailsUrl = "$YOUTUBE_BASE_URL/videos".toHttpUrl().newBuilder()
            .addQueryParameter("part", "snippet,contentDetails,statistics")
            .addQueryParameter("id", videoIds.joinToString(","))
            .addQueryParameter("key", YOUTUBE_API_KEY)
            .build()

        val detailsRaw = executeGetRequest(detailsUrl.toString()) ?: return@withContext emptyList()
        parseVideoListResponse(detailsRaw)
    }

    suspend fun resolvePlayableStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext null
        resolvedStreamCache[videoId]?.let { return@withContext it }

        val encodedId = URLEncoder.encode(videoId, "UTF-8")
        val endpoint = "$STREAM_RESOLVER_BASE_URL/$encodedId"
        val raw = executeGetRequest(endpoint) ?: return@withContext null

        val json = JSONObject(raw)
        val hlsUrl = json.optString("hls").ifBlank { json.optString("hlsUrl") }
        if (hlsUrl.startsWith("http")) {
            resolvedStreamCache[videoId] = hlsUrl
            return@withContext hlsUrl
        }

        val videoStreams = json.optJSONArray("videoStreams") ?: json.optJSONArray("formatStreams")
        if (videoStreams != null) {
            for (i in 0 until videoStreams.length()) {
                val streamObj = videoStreams.getJSONObject(i)
                val url = streamObj.optString("url")
                val isVideoOnly = streamObj.optBoolean("videoOnly", false)
                val mimeType = streamObj.optString("mimeType")
                if (url.startsWith("http") && !isVideoOnly && mimeType.contains("mp4")) {
                    resolvedStreamCache[videoId] = url
                    return@withContext url
                }
            }
        }
        null
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val url = "https://suggestqueries.google.com/complete/search".toHttpUrl().newBuilder()
            .addQueryParameter("client", "firefox")
            .addQueryParameter("ds", "yt")
            .addQueryParameter("hl", "vi")
            .addQueryParameter("q", trimmed)
            .build()

        val rawResponse = executeGetRequest(url.toString()) ?: return@withContext emptyList()
        return@withContext try {
            val rootArray = JSONArray(rawResponse)
            val suggestionsArray = rootArray.optJSONArray(1) ?: return@withContext emptyList()
            List(suggestionsArray.length().coerceAtMost(8)) { index ->
                suggestionsArray.optString(index)
            }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getRecentSearches(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREF_SEARCH_STORAGE, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { index -> array.optString(index) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRecentSearch(context: Context, query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return

        val current = getRecentSearches(context).toMutableList()
        current.removeAll { it.equals(trimmed, ignoreCase = true) }
        current.add(0, trimmed)

        val array = JSONArray()
        current.take(6).forEach { array.put(it) }

        context.getSharedPreferences(PREF_SEARCH_STORAGE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT_SEARCHES, array.toString())
            .apply()
    }

    fun removeRecentSearch(context: Context, query: String) {
        val current = getRecentSearches(context).toMutableList()
        current.removeAll { it.equals(query, ignoreCase = true) }

        val array = JSONArray()
        current.forEach { array.put(it) }

        context.getSharedPreferences(PREF_SEARCH_STORAGE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT_SEARCHES, array.toString())
            .apply()
    }

    private fun parseVideoListResponse(rawJson: String): List<VideoItem> {
        val root = JSONObject(rawJson)
        val items = root.optJSONArray("items") ?: return emptyList()

        return List(items.length()) { index ->
            val item = items.getJSONObject(index)
            val id = item.optString("id")
            val snippet = item.getJSONObject("snippet")
            val contentDetails = item.optJSONObject("contentDetails")
            val statistics = item.optJSONObject("statistics")

            val viewCount = statistics?.optString("viewCount")?.toLongOrNull() ?: 0L
            val isoDuration = contentDetails?.optString("duration").orEmpty()

            VideoItem(
                id = id,
                title = snippet.optString("title"),
                channelName = snippet.optString("channelTitle"),
                viewsAndTime = formatVietnameseViews(viewCount),
                durationText = formatIso8601Duration(isoDuration),
                streamUrl = "",
                thumbnailUrl = extractBestThumbnail(snippet.optJSONObject("thumbnails"))
            )
        }
    }

    private fun executeGetRequest(url: String): String? {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractBestThumbnail(thumbnails: JSONObject?): String {
        if (thumbnails == null) return ""
        return thumbnails.optJSONObject("high")?.optString("url")
            ?: thumbnails.optJSONObject("medium")?.optString("url")
            ?: thumbnails.optJSONObject("default")?.optString("url")
            ?: ""
    }

    private fun formatVietnameseViews(views: Long): String {
        return when {
            views >= 1_000_000L -> String.format(Locale("vi", "VN"), "%.1f Tr lượt xem", views / 1_000_000.0)
            views >= 1_000L -> String.format(Locale("vi", "VN"), "%.1f N lượt xem", views / 1_000.0)
            views > 0L -> "$views lượt xem"
            else -> "Mới phát hành"
        }
    }

    private fun formatIso8601Duration(iso: String): String {
        if (iso.isBlank() || iso == "P0D") return "LIVE"
        val regex = Regex("PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?")
        val match = regex.matchEntire(iso) ?: return "00:00"

        val hours = match.groupValues[1].toIntOrNull() ?: 0
        val minutes = match.groupValues[2].toIntOrNull() ?: 0
        val seconds = match.groupValues[3].toIntOrNull() ?: 0

        return if (hours > 0) {
            String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
        }
    }
}
