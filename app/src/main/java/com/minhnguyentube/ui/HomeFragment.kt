package com.minhnguyentube.ui

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.minhnguyentube.MainActivity
import com.minhnguyentube.R
import com.minhnguyentube.data.VideoItem
import com.minhnguyentube.data.VideoRepository
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.TimeUnit

class HomeFragment : Fragment(R.layout.fragment_home) {

    private lateinit var musicChartAdapter: VideoGlassAdapter
    private lateinit var trendingAdapter: VideoGlassAdapter
    private var currentVietnamMusicChart: List<VideoItem> = emptyList()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val mainActivity = activity as? MainActivity ?: return
        val tvCountdown = view.findViewById<TextView>(R.id.tv_christmas_countdown)
        val switchChristmas = view.findViewById<SwitchCompat>(R.id.switch_christmas_theme)
        val btnPlayAllNewMusic = view.findViewById<Button>(R.id.btn_play_all_new_music)
        val btnMusicCharts = view.findViewById<View>(R.id.btn_music_charts)
        val btnQuickSearch = view.findViewById<View>(R.id.btn_quick_search)
        val rvNewMusic = view.findViewById<RecyclerView>(R.id.rv_new_music_videos)
        val rvTrending = view.findViewById<RecyclerView>(R.id.rv_trending_videos)

        val daysLeft = calculateDaysUntilChristmas()
        tvCountdown.text = if (daysLeft > 0) {
            "❄ Còn $daysLeft ngày nữa là Giáng sinh"
        } else {
            "🎄 Chúc mừng Giáng sinh!"
        }

        switchChristmas.isChecked = mainActivity.snowfallView.isSnowEnabled
        switchChristmas.setOnCheckedChangeListener { _, isChecked ->
            mainActivity.snowfallView.isSnowEnabled = isChecked
        }

        view.findViewById<View>(R.id.card_dau_an_2026).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.nav_host_container, YearRecapFragment())
                .addToBackStack("YearRecap")
                .commit()
        }

        musicChartAdapter = VideoGlassAdapter(
            items = emptyList(),
            onVideoClick = { video -> mainActivity.playVideo(video) },
            onMoreClick = { video ->
                PlaylistPickerDialogHelper.showSaveToPlaylistDialog(requireContext(), video)
            }
        )
        rvNewMusic.adapter = musicChartAdapter

        trendingAdapter = VideoGlassAdapter(
            items = emptyList(),
            onVideoClick = { video -> mainActivity.playVideo(video) },
            onMoreClick = { video ->
                PlaylistPickerDialogHelper.showSaveToPlaylistDialog(requireContext(), video)
            }
        )
        rvTrending.adapter = trendingAdapter

        btnMusicCharts.setOnClickListener {
            rvNewMusic.requestFocus()
            Toast.makeText(requireContext(), "Đang hiển thị BXH Âm nhạc Việt Nam", Toast.LENGTH_SHORT).show()
        }

        btnQuickSearch.setOnClickListener {
            mainActivity.switchFragment(SearchFragment())
        }

        btnPlayAllNewMusic.setOnClickListener {
            if (currentVietnamMusicChart.isEmpty()) {
                Toast.makeText(requireContext(), "Đang tải danh sách nhạc...", Toast.LENGTH_SHORT).show()
            } else {
                mainActivity.playPlaylist(currentVietnamMusicChart)
            }
        }

        loadHomeFeeds()
    }

    private fun loadHomeFeeds() {
        viewLifecycleOwner.lifecycleScope.launch {
            val vnMusicChart = VideoRepository.fetchVietnamMusicChart(maxResults = 15)
            if (vnMusicChart.isNotEmpty()) {
                currentVietnamMusicChart = vnMusicChart
                musicChartAdapter.updateData(vnMusicChart)
            }

            val trendingVideos = VideoRepository.fetchVietnamTrending(maxResults = 15)
            if (trendingVideos.isNotEmpty()) {
                trendingAdapter.updateData(trendingVideos)
            }
        }
    }

    private fun calculateDaysUntilChristmas(): Long {
        val today = Calendar.getInstance()
        val christmas = Calendar.getInstance().apply {
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 25)
            if (before(today)) add(Calendar.YEAR, 1)
        }
        return TimeUnit.MILLISECONDS.toDays(christmas.timeInMillis - today.timeInMillis)
    }
}
