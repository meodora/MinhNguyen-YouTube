package com.minhnguyentube.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.minhnguyentube.MainActivity
import com.minhnguyentube.R
import com.minhnguyentube.data.UserPlaylist
import com.minhnguyentube.data.VideoItem
import com.minhnguyentube.data.WatchHistoryManager

class LibraryFragment : Fragment(R.layout.fragment_library) {

    private lateinit var continueWatchingAdapter: ContinueWatchingAdapter
    private lateinit var playlistAdapter: PersonalPlaylistAdapter
    private lateinit var tvPlaylistHeader: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvPlaylistHeader = view.findViewById(R.id.tv_personal_playlist_header)
        val rvContinueWatching = view.findViewById<RecyclerView>(R.id.rv_continue_watching)
        val rvPersonalPlaylists = view.findViewById<RecyclerView>(R.id.rv_personal_playlists)
        val btnCreatePlaylist = view.findViewById<View>(R.id.btn_create_new_playlist)

        view.findViewById<View>(R.id.card_year_recap).setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.nav_host_container, YearRecapFragment())
                .addToBackStack("YearRecap")
                .commit()
        }

        continueWatchingAdapter = ContinueWatchingAdapter(emptyList()) { video ->
            (activity as? MainActivity)?.playVideo(video, video.lastPositionMs)
        }
        rvContinueWatching.adapter = continueWatchingAdapter

        playlistAdapter = PersonalPlaylistAdapter(
            playlists = emptyList(),
            onOpenDetailClick = { playlist -> showPlaylistDetailDialog(playlist) },
            onPlayAllClick = { playlist -> playEntirePlaylist(playlist) },
            onDeleteClick = { playlist -> confirmDeletePlaylist(playlist) }
        )
        rvPersonalPlaylists.adapter = playlistAdapter

        btnCreatePlaylist.setOnClickListener {
            showCreatePlaylistDialog()
        }

        refreshLibraryData()
    }

    override fun onResume() {
        super.onResume()
        refreshLibraryData()
    }

    private fun refreshLibraryData() {
        if (!isAdded) return
        val historyList = WatchHistoryManager.getWatchHistory(requireContext())
        continueWatchingAdapter.updateData(historyList)

        val playlists = WatchHistoryManager.getPlaylists(requireContext())
        tvPlaylistHeader.text = "Danh sách phát cá nhân (${playlists.size})"
        playlistAdapter.updateData(playlists)
    }

    private fun showCreatePlaylistDialog() {
        val input = EditText(requireContext()).apply {
            hint = "Nhập tên danh sách phát..."
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Tạo danh sách mới")
            .setView(input)
            .setPositiveButton("Tạo") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    WatchHistoryManager.createPlaylist(requireContext(), name)
                    refreshLibraryData()
                    Toast.makeText(requireContext(), "Đã tạo: $name", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun playEntirePlaylist(playlist: UserPlaylist) {
        if (playlist.videos.isEmpty()) {
            Toast.makeText(requireContext(), "Danh sách "${playlist.name}" chưa có video nào", Toast.LENGTH_SHORT).show()
            return
        }
        (activity as? MainActivity)?.playPlaylist(playlist.videos)
    }

    private fun showPlaylistDetailDialog(playlist: UserPlaylist) {
        if (playlist.videos.isEmpty()) {
            AlertDialog.Builder(requireContext())
                .setTitle(playlist.name)
                .setMessage("Danh sách phát này hiện đang trống. Bạn có thể thêm video bằng nút 3 chấm trên mỗi thẻ video.")
                .setNegativeButton("Đóng", null)
                .show()
            return
        }

        val videoTitles = playlist.videos.mapIndexed { index, video ->
            "${index + 1}. ${video.title} (${video.durationText})"
        }.toTypedArray()

        AlertDialog.Builder(requireContext())
            .setTitle("${playlist.name} (${playlist.videos.size} video)")
            .setItems(videoTitles) { _, which ->
                val selectedVideo = playlist.videos[which]
                showVideoInPlaylistOptions(playlist, selectedVideo)
            }
            .setPositiveButton("Phát toàn bộ") { _, _ ->
                playEntirePlaylist(playlist)
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun showVideoInPlaylistOptions(playlist: UserPlaylist, video: VideoItem) {
        val actions = arrayOf("Phát ngay video này", "Gỡ khỏi "${playlist.name}"")
        AlertDialog.Builder(requireContext())
            .setTitle(video.title)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> (activity as? MainActivity)?.playVideo(video)
                    1 -> {
                        WatchHistoryManager.setVideoInPlaylist(
                            context = requireContext(),
                            playlistId = playlist.id,
                            video = video,
                            shouldInclude = false
                        )
                        refreshLibraryData()
                        Toast.makeText(requireContext(), "Đã gỡ video khỏi danh sách", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun confirmDeletePlaylist(playlist: UserPlaylist) {
        AlertDialog.Builder(requireContext())
            .setTitle("Xóa danh sách phát?")
            .setMessage("Bạn có chắc chắn muốn xóa danh sách "${playlist.name}" không?")
            .setPositiveButton("Xóa") { _, _ ->
                WatchHistoryManager.deletePlaylist(requireContext(), playlist.id)
                refreshLibraryData()
                Toast.makeText(requireContext(), "Đã xóa "${playlist.name}"", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}
