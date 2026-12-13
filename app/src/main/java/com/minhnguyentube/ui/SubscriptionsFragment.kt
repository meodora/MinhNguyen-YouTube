package com.minhnguyentube.ui

import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.google.android.material.chip.ChipGroup
import com.minhnguyentube.MainActivity
import com.minhnguyentube.R
import com.minhnguyentube.data.VideoItem

data class SubscribedChannel(
    val id: String,
    val name: String,
    val avatarUrl: String,
    val hasNewVideo: Boolean = true
)

class SubscriptionsFragment : Fragment(R.layout.fragment_subscriptions) {

    companion object {
        private const val PREF_NAME = "9tube_storage"
        private const val KEY_YT_ACCOUNT_EMAIL = "yt_account_email"
        private const val KEY_HIDE_LOGIN_PROMPT = "hide_yt_login_prompt"
    }

    private lateinit var channelAdapter: SubscribedChannelAdapter
    private lateinit var videoAdapter: VideoGlassAdapter

    private var selectedChannelId: String? = null
    private var allSubscriptionVideos: List<VideoItem> = emptyList()
    private var channelList: List<SubscribedChannel> = emptyList()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val rvChannels = view.findViewById<RecyclerView>(R.id.rv_subscribed_channels)
        val rvVideos = view.findViewById<RecyclerView>(R.id.rv_subscription_videos)
        val btnAllChannels = view.findViewById<TextView>(R.id.btn_all_channels)
        val chipGroupFilter = view.findViewById<ChipGroup>(R.id.chip_group_sub_filter)
        val tvVideosHeader = view.findViewById<TextView>(R.id.tv_sub_videos_header)

        setupYoutubeAccountCard(view)

        channelList = getDefaultChannels()
        allSubscriptionVideos = getDefaultSubscriptionVideos()

        channelAdapter = SubscribedChannelAdapter(
            channels = channelList,
            selectedChannelId = selectedChannelId,
            onChannelClick = { channel ->
                selectedChannelId = if (selectedChannelId == channel.id) null else channel.id
                channelAdapter.setSelectedChannel(selectedChannelId)
                tvVideosHeader.text = if (selectedChannelId == null) {
                    "Video mới từ kênh theo dõi"
                } else {
                    "Video từ ${channel.name}"
                }
                applyFilters(chipGroupFilter.checkedChipId)
            }
        )
        rvChannels.adapter = channelAdapter

        videoAdapter = VideoGlassAdapter(
            items = allSubscriptionVideos,
            onVideoClick = { video ->
                (activity as? MainActivity)?.playVideo(video)
            },
            onMoreClick = { video ->
                PlaylistPickerDialogHelper.showSaveToPlaylistDialog(requireContext(), video)
            }
        )
        rvVideos.adapter = videoAdapter

        btnAllChannels.setOnClickListener {
            selectedChannelId = null
            channelAdapter.setSelectedChannel(null)
            tvVideosHeader.text = "Video mới từ kênh theo dõi"
            applyFilters(chipGroupFilter.checkedChipId)
            showAllChannelsDialog()
        }

        chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: R.id.chip_sub_all
            applyFilters(checkedId)
        }
    }

    private fun setupYoutubeAccountCard(rootView: View) {
        val prefs = requireContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val cardLoginPrompt = rootView.findViewById<View>(R.id.card_youtube_login_prompt)
        val cardAccountStatus = rootView.findViewById<View>(R.id.card_youtube_account_status)
        val tvLoggedInAccount = rootView.findViewById<TextView>(R.id.tv_logged_in_account)
        val btnSignIn = rootView.findViewById<Button>(R.id.btn_youtube_sign_in)
        val btnDismissPrompt = rootView.findViewById<Button>(R.id.btn_dismiss_login_prompt)
        val btnSignOut = rootView.findViewById<TextView>(R.id.btn_youtube_sign_out)

        fun refreshAccountState() {
            val savedEmail = prefs.getString(KEY_YT_ACCOUNT_EMAIL, null)
            val isPromptDismissed = prefs.getBoolean(KEY_HIDE_LOGIN_PROMPT, false)

            if (!savedEmail.isNullOrBlank()) {
                cardLoginPrompt.visibility = View.GONE
                cardAccountStatus.visibility = View.VISIBLE
                tvLoggedInAccount.text = "Đã đồng bộ YouTube: $savedEmail"
            } else {
                cardAccountStatus.visibility = View.GONE
                cardLoginPrompt.visibility = if (isPromptDismissed) View.GONE else View.VISIBLE
            }
        }

        btnSignIn.setOnClickListener {
            val inputEmail = EditText(requireContext()).apply {
                hint = "Nhập email tài khoản YouTube / Google..."
            }
            AlertDialog.Builder(requireContext())
                .setTitle("Đăng nhập YouTube")
                .setMessage("Nhập địa chỉ email để đồng bộ danh sách kênh đăng ký:")
                .setView(inputEmail)
                .setPositiveButton("Đồng bộ") { _, _ ->
                    val email = inputEmail.text.toString().trim()
                    if (email.isNotEmpty()) {
                        prefs.edit()
                            .putString(KEY_YT_ACCOUNT_EMAIL, email)
                            .putBoolean(KEY_HIDE_LOGIN_PROMPT, false)
                            .apply()
                        refreshAccountState()
                        Toast.makeText(requireContext(), "Đã đồng bộ kênh từ $email", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Hủy", null)
                .show()
        }

        btnDismissPrompt.setOnClickListener {
            prefs.edit().putBoolean(KEY_HIDE_LOGIN_PROMPT, true).apply()
            cardLoginPrompt.visibility = View.GONE
        }

        btnSignOut.setOnClickListener {
            prefs.edit().remove(KEY_YT_ACCOUNT_EMAIL).apply()
            refreshAccountState()
            Toast.makeText(requireContext(), "Đã đăng xuất tài khoản YouTube", Toast.LENGTH_SHORT).show()
        }

        refreshAccountState()
    }

    private fun applyFilters(checkedChipId: Int) {
        var filtered = allSubscriptionVideos

        if (selectedChannelId != null) {
            val targetChannel = channelList.firstOrNull { it.id == selectedChannelId }
            if (targetChannel != null) {
                filtered = filtered.filter { it.channelName.equals(targetChannel.name, ignoreCase = true) }
            }
        }

        filtered = when (checkedChipId) {
            R.id.chip_sub_today -> filtered.filter {
                it.viewsAndTime.contains("giờ", ignoreCase = true) ||
                    it.viewsAndTime.contains("phút", ignoreCase = true)
            }
            R.id.chip_sub_music -> filtered.filter {
                it.title.contains("MV", ignoreCase = true) ||
                    it.title.contains("Official", ignoreCase = true) ||
                    it.title.contains("Nhạc", ignoreCase = true) ||
                    it.title.contains("Mix", ignoreCase = true)
            }
            else -> filtered
        }

        videoAdapter.updateData(filtered)
    }

    private fun showAllChannelsDialog() {
        val names = channelList.map { it.name }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle("Tất cả kênh đã đăng ký (${channelList.size})")
            .setItems(names) { _, which ->
                val chosen = channelList[which]
                selectedChannelId = chosen.id
                channelAdapter.setSelectedChannel(chosen.id)
                view?.findViewById<TextView>(R.id.tv_sub_videos_header)?.text = "Video từ ${chosen.name}"
                val chipId = view?.findViewById<ChipGroup>(R.id.chip_group_sub_filter)?.checkedChipId ?: R.id.chip_sub_all
                applyFilters(chipId)
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun getDefaultChannels(): List<SubscribedChannel> = listOf(
        SubscribedChannel("ch_1", "Minh Nguyễn", "", hasNewVideo = true),
        SubscribedChannel("ch_2", "Sơn Tùng M-TP", "", hasNewVideo = true),
        SubscribedChannel("ch_3", "V-Pop Hits", "", hasNewVideo = true),
        SubscribedChannel("ch_4", "Chillies Official", "", hasNewVideo = false),
        SubscribedChannel("ch_5", "Đen Vâu Official", "", hasNewVideo = true)
    )

    private fun getDefaultSubscriptionVideos(): List<VideoItem> = listOf(
        VideoItem(
            id = "sub_v1",
            title = "Tuyển Tập Nhạc Giáng Sinh & Acoustic Chill Đêm Đông 2026 (Official Mix)",
            channelName = "Minh Nguyễn",
            viewsAndTime = "42 N lượt xem • 2 giờ trước",
            durationText = "38:15",
            streamUrl = "",
            thumbnailUrl = ""
        ),
        VideoItem(
            id = "sub_v2",
            title = "Đừng Làm Trái Tim Anh Đau - Official Music Video",
            channelName = "Sơn Tùng M-TP",
            viewsAndTime = "1,8 Tr lượt xem • 5 giờ trước",
            durationText = "04:36",
            streamUrl = "",
            thumbnailUrl = ""
        ),
        VideoItem(
            id = "sub_v3",
            title = "Top 20 Ca Khúc Nhạc Trẻ Việt Nam Nghe Nhiều Nhất Tuần",
            channelName = "V-Pop Hits",
            viewsAndTime = "190 N lượt xem • 1 ngày trước",
            durationText = "54:10",
            streamUrl = "",
            thumbnailUrl = ""
        ),
        VideoItem(
            id = "sub_v4",
            title = "Vùng Ký Ức - Live Session Full Band (Official Video)",
            channelName = "Chillies Official",
            viewsAndTime = "615 N lượt xem • 2 ngày trước",
            durationText = "05:12",
            streamUrl = "",
            thumbnailUrl = ""
        )
    )

    private class SubscribedChannelAdapter(
        private val channels: List<SubscribedChannel>,
        private var selectedChannelId: String?,
        private val onChannelClick: (SubscribedChannel) -> Unit
    ) : RecyclerView.Adapter<SubscribedChannelAdapter.ChannelViewHolder>() {

        class ChannelViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val frameAvatar: FrameLayout = view.findViewById(R.id.frame_channel_avatar)
            val ivAvatar: ImageView = view.findViewById(R.id.iv_channel_avatar)
            val viewDot: View = view.findViewById(R.id.view_new_video_dot)
            val tvName: TextView = view.findViewById(R.id.tv_subscribed_channel_name)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_subscribed_channel, parent, false)
            return ChannelViewHolder(view)
        }

        override fun onBindViewHolder(holder: ChannelViewHolder, position: Int) {
            val channel = channels[position]
            val isSelected = channel.id == selectedChannelId

            holder.tvName.text = channel.name
            holder.tvName.setTextColor(
                holder.itemView.context.getColor(
                    if (isSelected) R.color.nine_pink_accent else R.color.text_secondary
                )
            )
            holder.frameAvatar.setBackgroundResource(
                if (isSelected) R.drawable.bg_circle_avatar_selected else R.drawable.bg_circle_avatar
            )
            holder.viewDot.visibility = if (channel.hasNewVideo) View.VISIBLE else View.GONE

            holder.ivAvatar.load(channel.avatarUrl.ifBlank { null }) {
                crossfade(200)
                transformations(CircleCropTransformation())
                placeholder(android.R.drawable.sym_def_app_icon)
                error(android.R.drawable.sym_def_app_icon)
            }

            holder.itemView.setOnClickListener { onChannelClick(channel) }
        }

        override fun getItemCount(): Int = channels.size

        fun setSelectedChannel(channelId: String?) {
            selectedChannelId = channelId
            notifyDataSetChanged()
        }
    }
}
