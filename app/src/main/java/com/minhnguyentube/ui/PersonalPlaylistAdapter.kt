package com.minhnguyentube.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.minhnguyentube.R
import com.minhnguyentube.data.UserPlaylist

class PersonalPlaylistAdapter(
    private var playlists: List<UserPlaylist>,
    private val onOpenDetailClick: (UserPlaylist) -> Unit,
    private val onPlayAllClick: (UserPlaylist) -> Unit,
    private val onDeleteClick: (UserPlaylist) -> Unit
) : RecyclerView.Adapter<PersonalPlaylistAdapter.PlaylistViewHolder>() {

    class PlaylistViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivCover: ImageView = view.findViewById(R.id.iv_playlist_cover)
        val tvBadgeCount: TextView = view.findViewById(R.id.tv_playlist_badge_count)
        val tvName: TextView = view.findViewById(R.id.tv_playlist_name)
        val tvVideoCount: TextView = view.findViewById(R.id.tv_playlist_video_count)
        val btnPlayAll: ImageButton = view.findViewById(R.id.btn_play_all_playlist)
        val btnDelete: ImageButton = view.findViewById(R.id.btn_delete_playlist)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaylistViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_personal_playlist, parent, false)
        return PlaylistViewHolder(view)
    }

    override fun onBindViewHolder(holder: PlaylistViewHolder, position: Int) {
        val playlist = playlists[position]
        val videoCount = playlist.videos.size

        holder.tvName.text = playlist.name
        holder.tvBadgeCount.text = videoCount.toString()
        holder.tvVideoCount.text = if (videoCount > 0) {
            "$videoCount video • Chạm để xem chi tiết"
        } else {
            "Chưa có video nào"
        }

        val coverUrl = playlist.videos.firstOrNull()?.thumbnailUrl.orEmpty()
        holder.ivCover.load(coverUrl.ifBlank { null }) {
            crossfade(250)
            placeholder(android.R.drawable.ic_media_play)
            error(android.R.drawable.ic_media_play)
        }

        holder.btnPlayAll.alpha = if (videoCount > 0) 1.0f else 0.45f

        holder.itemView.setOnClickListener { onOpenDetailClick(playlist) }
        holder.btnPlayAll.setOnClickListener { onPlayAllClick(playlist) }
        holder.btnDelete.setOnClickListener { onDeleteClick(playlist) }
    }

    override fun getItemCount(): Int = playlists.size

    fun updateData(newPlaylists: List<UserPlaylist>) {
        playlists = newPlaylists
        notifyDataSetChanged()
    }
}
