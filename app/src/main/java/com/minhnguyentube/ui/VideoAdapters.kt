package com.minhnguyentube.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.minhnguyentube.R
import com.minhnguyentube.data.VideoItem

class VideoGlassAdapter(
    private var items: List<VideoItem>,
    private val onVideoClick: (VideoItem) -> Unit,
    private val onMoreClick: ((VideoItem) -> Unit)? = null
) : RecyclerView.Adapter<VideoGlassAdapter.VideoViewHolder>() {

    class VideoViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivThumbnail: ImageView = view.findViewById(R.id.iv_video_thumbnail)
        val tvTitle: TextView = view.findViewById(R.id.tv_video_title)
        val tvChannel: TextView = view.findViewById(R.id.tv_channel_name)
        val tvMeta: TextView = view.findViewById(R.id.tv_video_meta)
        val tvDuration: TextView = view.findViewById(R.id.tv_video_duration)
        val btnMore: ImageButton = view.findViewById(R.id.btn_video_more)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_video_glass, parent, false)
        return VideoViewHolder(view)
    }

    override fun onBindViewHolder(holder: VideoViewHolder, position: Int) {
        val video = items[position]
        holder.tvTitle.text = video.title
        holder.tvChannel.text = video.channelName
        holder.tvMeta.text = video.viewsAndTime
        holder.tvDuration.text = video.durationText

        holder.ivThumbnail.load(video.thumbnailUrl.ifBlank { null }) {
            crossfade(250)
            placeholder(android.R.drawable.ic_media_play)
            error(android.R.drawable.ic_media_play)
        }

        holder.itemView.setOnClickListener { onVideoClick(video) }
        holder.btnMore.setOnClickListener { onMoreClick?.invoke(video) }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<VideoItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}

class ContinueWatchingAdapter(
    private var items: List<VideoItem>,
    private val onResumeClick: (VideoItem) -> Unit
) : RecyclerView.Adapter<ContinueWatchingAdapter.ContinueViewHolder>() {

    class ContinueViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivThumbnail: ImageView = view.findViewById(R.id.iv_cw_thumbnail)
        val tvTitle: TextView = view.findViewById(R.id.tv_cw_title)
        val tvChannel: TextView = view.findViewById(R.id.tv_cw_channel)
        val tvRemaining: TextView = view.findViewById(R.id.tv_cw_remaining)
        val tvDuration: TextView = view.findViewById(R.id.tv_cw_duration)
        val pbProgress: ProgressBar = view.findViewById(R.id.pb_cw_progress)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContinueViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_continue_watching, parent, false)
        return ContinueViewHolder(view)
    }

    override fun onBindViewHolder(holder: ContinueViewHolder, position: Int) {
        val video = items[position]
        holder.tvTitle.text = video.title
        holder.tvChannel.text = video.channelName
        holder.tvDuration.text = video.durationText
        holder.pbProgress.progress = video.getProgressPercent()

        holder.ivThumbnail.load(video.thumbnailUrl.ifBlank { null }) {
            crossfade(250)
            placeholder(android.R.drawable.ic_media_play)
            error(android.R.drawable.ic_media_play)
        }

        val remainingText = video.getRemainingMinutesText()
        holder.tvRemaining.visibility = if (remainingText.isNotEmpty()) View.VISIBLE else View.GONE
        holder.tvRemaining.text = remainingText

        holder.itemView.setOnClickListener { onResumeClick(video) }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<VideoItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
