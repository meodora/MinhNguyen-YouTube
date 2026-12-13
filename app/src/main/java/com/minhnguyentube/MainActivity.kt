package com.minhnguyentube

import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.minhnguyentube.data.VideoItem
import com.minhnguyentube.data.VideoRepository
import com.minhnguyentube.data.WatchHistoryManager
import com.minhnguyentube.player.PipHelper
import com.minhnguyentube.player.PlaybackSpeedManager
import com.minhnguyentube.player.VideoQualityManager
import com.minhnguyentube.service.PlaybackService
import com.minhnguyentube.ui.FullPlayerBottomSheetFragment
import com.minhnguyentube.ui.HomeFragment
import com.minhnguyentube.ui.LibraryFragment
import com.minhnguyentube.ui.ResumePlaybackDialogFragment
import com.minhnguyentube.ui.SearchFragment
import com.minhnguyentube.ui.SnowfallView
import com.minhnguyentube.ui.SubscriptionsFragment
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var currentPlayingVideo: VideoItem? = null

    lateinit var snowfallView: SnowfallView
    private lateinit var miniPlayerCard: LinearLayout
    private lateinit var miniPlayerView: PlayerView
    private lateinit var tvMiniTitle: TextView
    private lateinit var btnMiniPlayPause: ImageButton
    private lateinit var bottomNavBar: BottomNavigationView

    var isManualAudioOnly: Boolean = false
    var isFullPlayerVisible: Boolean = false
    var onSessionExtrasUpdated: ((Bundle) -> Unit)? = null

    private var currentVideoWidth: Int = 16
    private var currentVideoHeight: Int = 9

    private val sessionControllerListener = object : MediaController.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            onSessionExtrasUpdated?.invoke(extras)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            btnMiniPlayPause.setImageResource(
                if (isPlaying) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play
            )
            if (!isPlaying) persistCurrentProgress()
            updatePipConfiguration()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                currentVideoWidth = videoSize.width
                currentVideoHeight = videoSize.height
                updatePipConfiguration()
            }
        }
    }

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PipHelper.ACTION_PIP_CONTROL) return
            val controller = mediaController ?: return

            when (intent.getIntExtra(PipHelper.EXTRA_CONTROL_TYPE, 0)) {
                PipHelper.CONTROL_PLAY_PAUSE -> {
                    if (controller.isPlaying) controller.pause() else controller.play()
                    updatePipConfiguration()
                }
                PipHelper.CONTROL_REWIND_10S -> {
                    val target = (controller.currentPosition - 10_000L).coerceAtLeast(0L)
                    controller.seekTo(target)
                }
                PipHelper.CONTROL_FORWARD_10S -> {
                    val duration = controller.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                    val target = (controller.currentPosition + 10_000L).coerceAtMost(duration)
                    controller.seekTo(target)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        snowfallView = findViewById(R.id.snowfall_view)
        miniPlayerCard = findViewById(R.id.mini_player_card)
        miniPlayerView = findViewById(R.id.mini_player_view)
        tvMiniTitle = findViewById(R.id.tv_mini_title)
        btnMiniPlayPause = findViewById(R.id.btn_mini_play_pause)
        bottomNavBar = findViewById(R.id.bottom_nav_bar)

        setupBottomNavigation()
        setupMiniPlayerControls()

        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter(PipHelper.ACTION_PIP_CONTROL),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        if (savedInstanceState == null) {
            switchFragment(HomeFragment())
            checkAndShowAutoResumePopup()
        }
    }

    private fun setupBottomNavigation() {
        bottomNavBar.setOnItemSelectedListener { item ->
            val targetFragment: Fragment = when (item.itemId) {
                R.id.nav_home -> HomeFragment()
                R.id.nav_search -> SearchFragment()
                R.id.nav_subscriptions -> SubscriptionsFragment()
                R.id.nav_library -> LibraryFragment()
                else -> HomeFragment()
            }
            switchFragment(targetFragment)
            true
        }
    }

    fun switchFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_container, fragment)
            .commit()
    }

    private fun setupMiniPlayerControls() {
        miniPlayerCard.setOnClickListener {
            if (mediaController == null) return@setOnClickListener
            miniPlayerView.player = null
            isFullPlayerVisible = true
            updatePipConfiguration()
            FullPlayerBottomSheetFragment().show(supportFragmentManager, "FullPlayerBottomSheet")
        }

        btnMiniPlayPause.setOnClickListener {
            val controller = mediaController ?: return@setOnClickListener
            if (controller.isPlaying) controller.pause() else controller.play()
        }

        findViewById<ImageButton>(R.id.btn_mini_quality).setOnClickListener {
            showVideoQualityDialog()
        }

        findViewById<ImageButton>(R.id.btn_mini_speed).setOnClickListener {
            showPlaybackSpeedDialog()
        }
    }

    fun getMediaController(): MediaController? = mediaController

    fun reattachMiniPlayer() {
        isFullPlayerVisible = false
        miniPlayerView.player = mediaController
        updatePipConfiguration()
    }

    fun setVideoTrackDisabled(disabled: Boolean) {
        val controller = mediaController ?: return
        val currentlyDisabled = controller.trackSelectionParameters.disabledTrackTypes
            .contains(C.TRACK_TYPE_VIDEO)

        if (currentlyDisabled != disabled) {
            controller.trackSelectionParameters = controller.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
                .build()
        }
    }

    private fun checkAndShowAutoResumePopup() {
        if (!WatchHistoryManager.shouldShowAutoResumePopup(this)) return
        val lastVideo = WatchHistoryManager.getLastUnfinishedVideo(this) ?: return

        ResumePlaybackDialogFragment(lastVideo) { video, startFromBeginning ->
            val startPosition = if (startFromBeginning) 0L else video.lastPositionMs
            playVideo(video, startPosition)
        }.show(supportFragmentManager, "ResumePlaybackDialog")
    }

    fun playVideo(video: VideoItem, startPositionMs: Long = 0L) {
        val controller = mediaController ?: return
        currentPlayingVideo = video

        miniPlayerCard.visibility = View.VISIBLE
        tvMiniTitle.text = "Đang tải luồng phát: ${video.title}"

        lifecycleScope.launch {
            val playableUrl = video.streamUrl.ifBlank {
                VideoRepository.resolvePlayableStreamUrl(video.id).orEmpty()
            }

            if (playableUrl.isBlank()) {
                tvMiniTitle.text = video.title
                Toast.makeText(
                    this@MainActivity,
                    "Không lấy được luồng phát cho video này",
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }

            val resolvedVideo = video.copy(streamUrl = playableUrl)
            currentPlayingVideo = resolvedVideo
            tvMiniTitle.text = resolvedVideo.title

            val mediaItem = MediaItem.Builder()
                .setMediaId(resolvedVideo.id)
                .setUri(playableUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(resolvedVideo.title)
                        .setArtist(resolvedVideo.channelName)
                        .build()
                )
                .build()

            controller.setMediaItem(mediaItem, startPositionMs)
            controller.prepare()
            controller.play()
        }
    }

    fun playPlaylist(videos: List<VideoItem>) {
        val controller = mediaController ?: return
        if (videos.isEmpty()) return

        playVideo(videos.first(), startPositionMs = 0L)

        lifecycleScope.launch {
            val upcomingItems = mutableListOf<MediaItem>()
            for (video in videos.drop(1).take(15)) {
                val url = video.streamUrl.ifBlank {
                    VideoRepository.resolvePlayableStreamUrl(video.id).orEmpty()
                }
                if (url.isNotBlank()) {
                    upcomingItems.add(
                        MediaItem.Builder()
                            .setMediaId(video.id)
                            .setUri(url)
                            .setMediaMetadata(
                                MediaMetadata.Builder()
                                    .setTitle(video.title)
                                    .setArtist(video.channelName)
                                    .build()
                            )
                            .build()
                    )
                }
            }
            if (upcomingItems.isNotEmpty()) {
                controller.addMediaItems(upcomingItems)
            }
        }
    }

    private fun showVideoQualityDialog() {
        val controller = mediaController ?: return
        val options = VideoQualityManager.getQualityOptions(controller)
        val labels = options.map { it.label }.toTypedArray()
        val currentRes = VideoQualityManager.getSelectedResolution(controller)
        val checkedIndex = options.indexOfFirst { it.resolution == currentRes }
            .takeIf { it >= 0 } ?: (options.size - 1)

        AlertDialog.Builder(this)
            .setTitle("Chất lượng video")
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                val chosen = options[which]
                if (chosen.isSupported) {
                    VideoQualityManager.applyQuality(controller, chosen)
                    dialog.dismiss()
                } else {
                    Toast.makeText(this, "Video không hỗ trợ mức này", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showPlaybackSpeedDialog() {
        val controller = mediaController ?: return
        val options = PlaybackSpeedManager.SPEED_OPTIONS
        val labels = options.map { it.label }.toTypedArray()
        val checkedIndex = PlaybackSpeedManager.getSelectedIndex(controller)

        AlertDialog.Builder(this)
            .setTitle("Tốc độ phát")
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                PlaybackSpeedManager.applySpeed(controller, options[which].speed)
                dialog.dismiss()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun persistCurrentProgress() {
        val controller = mediaController ?: return
        val video = currentPlayingVideo ?: return
        WatchHistoryManager.saveWatchProgress(
            context = this,
            video = video,
            positionMs = controller.currentPosition,
            durationMs = controller.duration.coerceAtLeast(0L)
        )
    }

    fun updatePipConfiguration() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !PipHelper.isPipSupported(this)) return
        val isPlaying = mediaController?.isPlaying == true
        val shouldAutoEnter = isFullPlayerVisible && isPlaying && !isManualAudioOnly

        val sourceRect = Rect()
        if (!isFullPlayerVisible && miniPlayerCard.visibility == View.VISIBLE) {
            miniPlayerView.getGlobalVisibleRect(sourceRect)
        }

        val params = PipHelper.buildPipParams(
            context = this,
            isPlaying = isPlaying,
            autoEnterEnabled = shouldAutoEnter,
            videoWidth = currentVideoWidth,
            videoHeight = currentVideoHeight,
            sourceRectHint = sourceRect
        )
        setPictureInPictureParams(params)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            PipHelper.isPipSupported(this) &&
            isFullPlayerVisible &&
            !isManualAudioOnly &&
            mediaController?.isPlaying == true
        ) {
            val params = PipHelper.buildPipParams(
                context = this,
                isPlaying = true,
                autoEnterEnabled = true,
                videoWidth = currentVideoWidth,
                videoHeight = currentVideoHeight
            )
            enterPictureInPictureMode(params)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            bottomNavBar.visibility = View.GONE
            miniPlayerCard.visibility = View.GONE
            snowfallView.visibility = View.GONE
        } else {
            bottomNavBar.visibility = View.VISIBLE
            snowfallView.visibility = if (snowfallView.isSnowEnabled) View.VISIBLE else View.GONE
            if (mediaController?.mediaItemCount ?: 0 > 0) {
                miniPlayerCard.visibility = View.VISIBLE
            }
            if (lifecycle.currentState == Lifecycle.State.STOPPED) {
                mediaController?.pause()
            } else {
                updatePipConfiguration()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val sessionToken = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, sessionToken)
            .setListener(sessionControllerListener)
            .buildAsync()

        controllerFuture?.addListener({
            mediaController = controllerFuture?.get()?.apply {
                if (!isFullPlayerVisible) {
                    miniPlayerView.player = this
                }
                addListener(playerListener)
                if (!isManualAudioOnly) {
                    setVideoTrackDisabled(false)
                }
                if (mediaItemCount > 0) {
                    miniPlayerCard.visibility = View.VISIBLE
                    tvMiniTitle.text = currentMediaItem?.mediaMetadata?.title ?: ""
                }
                updatePipConfiguration()
            }
        }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        persistCurrentProgress()

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val isScreenOn = powerManager.isInteractive
        val isInPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode

        val shouldSwitchToBackgroundAudio = !isChangingConfigurations && (!isInPip || !isScreenOn)
        if (shouldSwitchToBackgroundAudio) {
            setVideoTrackDisabled(true)
        }

        miniPlayerView.player = null
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        mediaController = null
        super.onStop()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(pipActionReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onDestroy()
    }
}
