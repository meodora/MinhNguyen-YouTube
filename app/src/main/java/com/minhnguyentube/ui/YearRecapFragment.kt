package com.minhnguyentube.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.minhnguyentube.MainActivity
import com.minhnguyentube.R
import com.minhnguyentube.data.TopArtistStat
import com.minhnguyentube.data.TopSongStat
import com.minhnguyentube.data.YearRecapManager
import com.minhnguyentube.data.YearRecapSummary

class YearRecapFragment : Fragment(R.layout.fragment_year_recap) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val summary = YearRecapManager.buildYearRecap(requireContext())

        view.findViewById<ImageButton>(R.id.btn_recap_back).setOnClickListener {
            parentFragmentManager.popBackStack()
        }

        view.findViewById<TextView>(R.id.tv_recap_screen_title).text =
            "Tổng kết năm ${summary.year}"
        view.findViewById<TextView>(R.id.tv_recap_badge).text = summary.listenerBadge
        view.findViewById<TextView>(R.id.tv_total_listen_time).text = summary.getFormattedTotalTime()
        view.findViewById<TextView>(R.id.tv_recap_sub_metrics).text =
            "${summary.totalTracksCount} bài hát • ${summary.totalArtistsCount} nghệ sĩ đã nghe trong năm"

        val layoutEmpty = view.findViewById<View>(R.id.layout_recap_empty)
        val sectionArtists = view.findViewById<View>(R.id.section_top_artists)
        val sectionSongs = view.findViewById<View>(R.id.section_top_songs)

        if (summary.topSongs.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            sectionArtists.visibility = View.GONE
            sectionSongs.visibility = View.GONE
        } else {
            layoutEmpty.visibility = View.GONE
            sectionArtists.visibility = View.VISIBLE
            sectionSongs.visibility = View.VISIBLE

            val rvArtists = view.findViewById<RecyclerView>(R.id.rv_recap_top_artists)
            rvArtists.adapter = RecapArtistAdapter(summary.topArtists)

            val rvSongs = view.findViewById<RecyclerView>(R.id.rv_recap_top_songs)
            rvSongs.adapter = RecapSongAdapter(summary.topSongs) { selectedStat ->
                (activity as? MainActivity)?.playVideo(selectedStat.video)
            }
        }

        view.findViewById<Button>(R.id.btn_play_recap_top).setOnClickListener {
            if (summary.topSongs.isEmpty()) {
                Toast.makeText(requireContext(), "Chưa có bài hát để phát", Toast.LENGTH_SHORT).show()
            } else {
                val topVideos = summary.topSongs.map { it.video }
                (activity as? MainActivity)?.playPlaylist(topVideos)
            }
        }

        view.findViewById<Button>(R.id.btn_share_recap).setOnClickListener {
            shareRecapSummary(summary)
        }
    }

    private fun shareRecapSummary(summary: YearRecapSummary) {
        val topArtistName = summary.topArtists.firstOrNull()?.artistName ?: "Chưa có"
        val topSongTitle = summary.topSongs.firstOrNull()?.video?.title ?: "Chưa có"

        val shareText = buildString {
            appendLine("📊 Tổng kết năm ${summary.year} trên Minh Nguyễn Premium")
            appendLine("⏱ Tổng thời gian nghe: ${summary.getFormattedTotalTime()}")
            appendLine("🎤 Nghệ sĩ nghe nhiều nhất: $topArtistName")
            appendLine("🎵 Bài hát nghe nhiều nhất: $topSongTitle")
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        startActivity(Intent.createChooser(sendIntent, "Chia sẻ Tổng kết năm"))
    }

    private class RecapArtistAdapter(
        private val artists: List<TopArtistStat>
    ) : RecyclerView.Adapter<RecapArtistAdapter.ArtistViewHolder>() {

        class ArtistViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvRank: TextView = view.findViewById(R.id.tv_artist_rank_badge)
            val ivAvatar: ImageView = view.findViewById(R.id.iv_recap_artist_avatar)
            val tvName: TextView = view.findViewById(R.id.tv_recap_artist_name)
            val tvTime: TextView = view.findViewById(R.id.tv_recap_artist_time)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ArtistViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_recap_artist, parent, false)
            return ArtistViewHolder(view)
        }

        override fun onBindViewHolder(holder: ArtistViewHolder, position: Int) {
            val item = artists[position]
            holder.tvRank.text = "TOP ${item.rank}"
            holder.tvName.text = item.artistName
            holder.tvTime.text = "${item.getFormattedListenTime()} • ${item.trackCount} bài"

            holder.ivAvatar.load(item.avatarUrl.ifBlank { null }) {
                crossfade(200)
                transformations(CircleCropTransformation())
                placeholder(android.R.drawable.sym_def_app_icon)
                error(android.R.drawable.sym_def_app_icon)
            }
        }

        override fun getItemCount(): Int = artists.size
    }

    private class RecapSongAdapter(
        private val songs: List<TopSongStat>,
        private val onSongClick: (TopSongStat) -> Unit
    ) : RecyclerView.Adapter<RecapSongAdapter.SongViewHolder>() {

        class SongViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val tvRank: TextView = view.findViewById(R.id.tv_recap_rank_number)
            val ivThumb: ImageView = view.findViewById(R.id.iv_recap_song_thumb)
            val tvTitle: TextView = view.findViewById(R.id.tv_recap_song_title)
            val tvArtist: TextView = view.findViewById(R.id.tv_recap_song_artist)
            val tvStats: TextView = view.findViewById(R.id.tv_recap_song_stats)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SongViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_recap_rank, parent, false)
            return SongViewHolder(view)
        }

        override fun onBindViewHolder(holder: SongViewHolder, position: Int) {
            val item = songs[position]
            holder.tvRank.text = "#${item.rank}"
            holder.tvTitle.text = item.video.title
            holder.tvArtist.text = item.video.channelName
            holder.tvStats.text = "Đã nghe ${item.getFormattedListenTime()} • ${item.playCount} lượt"

            holder.ivThumb.load(item.video.thumbnailUrl.ifBlank { null }) {
                crossfade(250)
                placeholder(android.R.drawable.ic_media_play)
                error(android.R.drawable.ic_media_play)
            }

            holder.itemView.setOnClickListener { onSongClick(item) }
        }

        override fun getItemCount(): Int = songs.size
    }
}
