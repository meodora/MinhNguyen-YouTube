package com.minhnguyentube.ui

import android.app.AlertDialog
import android.content.Context
import android.widget.EditText
import android.widget.Toast
import com.minhnguyentube.data.VideoItem
import com.minhnguyentube.data.WatchHistoryManager

object PlaylistPickerDialogHelper {

    fun showSaveToPlaylistDialog(
        context: Context,
        video: VideoItem,
        onPlaylistsUpdated: (() -> Unit)? = null
    ) {
        val playlists = WatchHistoryManager.getPlaylists(context)

        if (playlists.isEmpty()) {
            showCreateAndSaveDialog(context, video, onPlaylistsUpdated)
            return
        }

        val labels = playlists.map { "${it.name} (${it.videos.size} video)" }.toTypedArray()
        val checkedItems = BooleanArray(playlists.size) { index ->
            playlists[index].videos.any { it.id == video.id }
        }

        AlertDialog.Builder(context)
            .setTitle("Lưu vào danh sách phát")
            .setMultiChoiceItems(labels, checkedItems) { _, which, isChecked ->
                checkedItems[which] = isChecked
            }
            .setNeutralButton("+ Tạo danh sách mới") { _, _ ->
                showCreateAndSaveDialog(context, video, onPlaylistsUpdated)
            }
            .setPositiveButton("Xong") { _, _ ->
                playlists.forEachIndexed { index, playlist ->
                    WatchHistoryManager.setVideoInPlaylist(
                        context = context,
                        playlistId = playlist.id,
                        video = video,
                        shouldInclude = checkedItems[index]
                    )
                }
                onPlaylistsUpdated?.invoke()
                Toast.makeText(context, "Đã cập nhật danh sách phát", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showCreateAndSaveDialog(
        context: Context,
        video: VideoItem,
        onPlaylistsUpdated: (() -> Unit)?
    ) {
        val input = EditText(context).apply {
            hint = "Nhập tên danh sách phát mới..."
        }

        AlertDialog.Builder(context)
            .setTitle("Tạo danh sách phát mới")
            .setView(input)
            .setPositiveButton("Tạo & Lưu") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    WatchHistoryManager.createPlaylist(context, name, initialVideo = video)
                    onPlaylistsUpdated?.invoke()
                    Toast.makeText(context, "Đã lưu vào "$name"", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}
