package com.minhnguyentube.ui

import android.app.AlertDialog
import android.app.Dialog
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.ui.PlayerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.minhnguyentube.MainActivity
import com.minhnguyentube.R
import com.minhnguyentube.player.PlaybackSpeedManager
import com.minhnguyentube.player.VideoQualityManager
import com.minhnguyentube.service.PlaybackService
import java.util.Locale

class FullPlayerBottomSheetFragment : BottomSheetDialogFragment() {

    private lateinit var fullPlayerView: PlayerView
    private lateinit var audioOnlyOverlay: LinearLayout
    private lateinit var tvVideoTitle: TextView
    private lateinit var tvChannelName: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var tvCurrentTime: TextView
    private lateinit var tvTotalTime: TextView
    private lateinit var btnPlayPause: ImageButton
    private lateinit var tvQualityLabel: TextView
    private lateinit var tvSpeedLabel: TextView
    private lateinit var tvBackgroundAudioLabel: TextView
    private lateinit var tvSleepTimerLabel: TextView

    private var doubleTapSeekController: DoubleTapSeekController? = null
    private var activeSleepMode: String = PlaybackService.MODE_OFF
    private var isUserSeeking = false
    private var isLandscapeFullscreen = false
    private val progressHandler = Handler(Looper.getMainLooper())

    private val progressRunnable = object : Runnable {
        override fun run() {
            updateSeekBarProgress()
            progressHandler.postDelayed(this, 500L)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            btnPlayPause.setImageResource(
                if (isPlaying) android.R.drawable.ic_media_pause
                else android.R.drawable.ic_media_play
            )
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            syncMetadata(mediaMetadata)
        }

        override fun onTracksChanged(tracks: Tracks) {
            syncQualityAndAudioOnlyState()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            tvSpeedLabel.text = PlaybackSpeedManager.formatSpeedText(playbackParameters.speed)
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener { dialogInterface ->
            val bottomSheet = (dialogInterface as BottomSheetDialog)
                .findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            bottomSheet?.let {
                it.layoutParams.height = ViewGroup.LayoutParams.MATCH_PARENT
                BottomSheetBehavior.from(it).apply {
                    state = BottomSheetBehavior.STATE_EXPANDED
                    skipCollapsed = true
                }
            }
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.fragment_full_player, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        fullPlayerView = view.findViewById(R.id.full_player_view)
        audioOnlyOverlay = view.findViewById(R.id.layout_audio_only_overlay)
        tvVideoTitle = view.findViewById(R.id.tv_full_video_title)
        tvChannelName = view.findViewById(R.id.tv_full_channel_name)
        seekBar = view.findViewById(R.id.seekbar_player)
        tvCurrentTime = view.findViewById(R.id.tv_current_time)
        tvTotalTime = view.findViewById(R.id.tv_total_time)
        btnPlayPause = view.findViewById(R.id.btn_full_play_pause)
        tvQualityLabel = view.findViewById(R.id.tv_full_quality_label)
        tvSpeedLabel = view.findViewById(R.id.tv_full_speed_label)
        tvBackgroundAudioLabel = view.findViewById(R.id.tv_background_audio_label)
        tvSleepTimerLabel = view.findViewById(R.id.tv_sleep_timer_label)

        val mainActivity = activity as? MainActivity
        val controller = mainActivity?.getMediaController() ?: run {
            dismiss()
            return
        }

        fullPlayerView.player = controller
        controller.addListener(playerListener)

        doubleTapSeekController = DoubleTapSeekController(
            targetView = fullPlayerView,
            player = controller,
            leftOverlay = view.findViewById(R.id.overlay_seek_backward),
            leftIcon = view.findViewById(R.id.iv_seek_backward_icon),
            leftLabel = view.findViewById(R.id.tv_seek_backward_label),
            rightOverlay = view.findViewById(R.id.overlay_seek_forward),
            rightIcon = view.findViewById(R.id.iv_seek_forward_icon),
            rightLabel = view.findViewById(R.id.tv_seek_forward_label),
            seekStepMs = 10_000L,
            onSingleTap = {
                if (controller.isPlaying) controller.pause() else controller.play()
            }
        ).also { it.attach() }

        syncMetadata(controller.mediaMetadata)
        syncQualityAndAudioOnlyState()
        syncSleepTimerUi(controller.sessionExtras)
        tvSpeedLabel.text = PlaybackSpeedManager.formatSpeedText(controller.playbackParameters.speed)
        btnPlayPause.setImageResource(
            if (controller.isPlaying) android.R.drawable.ic_media_pause
            else android.R.drawable.ic_media_play
        )

        mainActivity.onSessionExtrasUpdated = { extras ->
            if (isAdded) {
                syncSleepTimerUi(extras)
            }
        }

        setupControls(view, controller)
        progressHandler.post(progressRunnable)
    }

    private fun setupControls(view: View, controller: MediaController) {
        view.findViewById<ImageButton>(R.id.btn_collapse_player).setOnClickListener {
            dismiss()
        }

        view.findViewById<ImageButton>(R.id.btn_open_equalizer).setOnClickListener {
            EqualizerDialogHelper.show(requireContext())
        }

        view.findViewById<ImageButton>(R.id.btn_fullscreen_toggle).setOnClickListener {
            isLandscapeFullscreen = !isLandscapeFullscreen
            activity?.requestedOrientation = if (isLandscapeFullscreen) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }

        btnPlayPause.setOnClickListener {
            if (controller.isPlaying) controller.pause() else controller.play()
        }

        view.findViewById<ImageButton>(R.id.btn_full_prev).setOnClickListener {
            if (controller.hasPreviousMediaItem()) controller.seekToPreviousMediaItem()
        }

        view.findViewById<ImageButton>(R.id.btn_full_next).setOnClickListener {
            if (controller.hasNextMediaItem()) controller.seekToNextMediaItem()
        }

        view.findViewById<ImageButton>(R.id.btn_full_rew).setOnClickListener {
            controller.seekBack()
        }

        view.findViewById<ImageButton>(R.id.btn_full_ff).setOnClickListener {
            controller.seekForward()
        }

        view.findViewById<View>(R.id.btn_full_quality).setOnClickListener {
            showQualityDialog(controller)
        }

        view.findViewById<View>(R.id.btn_full_speed).setOnClickListener {
            showSpeedDialog(controller)
        }

        view.findViewById<View>(R.id.btn_background_audio).setOnClickListener {
            showBackgroundModeDialog(controller)
        }

        view.findViewById<View>(R.id.btn_sleep_timer).setOnClickListener {
            showSleepTimerDialog(controller)
        }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && controller.duration > 0) {
                    val targetMs = (controller.duration * progress) / 1000L
                    tvCurrentTime.text = formatDuration(targetMs)
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                isUserSeeking = true
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                isUserSeeking = false
                if (controller.duration > 0 && sb != null) {
                    val targetMs = (controller.duration * sb.progress) / 1000L
                    controller.seekTo(targetMs)
                }
            }
        })
    }

    private fun showQualityDialog(controller: MediaController) {
        val options = VideoQualityManager.getQualityOptions(controller)
        val labels = options.map { it.label }.toTypedArray()
        val currentRes = VideoQualityManager.getSelectedResolution(controller)
        val checkedIndex = options.indexOfFirst { it.resolution == currentRes }
            .takeIf { it >= 0 } ?: (options.size - 1)

        AlertDialog.Builder(requireContext())
            .setTitle("Chất lượng video")
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                val chosen = options[which]
                if (chosen.isSupported) {
                    VideoQualityManager.applyQuality(controller, chosen)
                    syncQualityAndAudioOnlyState()
                    dialog.dismiss()
                } else {
                    Toast.makeText(requireContext(), "Video không hỗ trợ mức này", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showSpeedDialog(controller: MediaController) {
        val options = PlaybackSpeedManager.SPEED_OPTIONS
        val labels = options.map { it.label }.toTypedArray()
        val checkedIndex = PlaybackSpeedManager.getSelectedIndex(controller)

        AlertDialog.Builder(requireContext())
            .setTitle("Tốc độ phát")
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                PlaybackSpeedManager.applySpeed(controller, options[which].speed)
                dialog.dismiss()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showBackgroundModeDialog(controller: MediaController) {
        val isAudioOnly = controller.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO)
        val modes = arrayOf(
            "Thu nhỏ ứng dụng & Tiếp tục phát nhạc nền",
            if (isAudioOnly) "Bật lại hình ảnh Video" else "Chỉ phát âm thanh (Tắt hình tiết kiệm pin)"
        )

        AlertDialog.Builder(requireContext())
            .setTitle("Chế độ phát trong nền")
            .setItems(modes) { _, which ->
                when (which) {
                    0 -> {
                        if (!controller.isPlaying) controller.play()
                        Toast.makeText(requireContext(), "Đang phát nhạc trong nền", Toast.LENGTH_SHORT).show()
                        activity?.moveTaskToBack(true)
                    }
                    1 -> {
                        val nextAudioOnly = !isAudioOnly
                        (activity as? MainActivity)?.isManualAudioOnly = nextAudioOnly
                        controller.trackSelectionParameters = controller.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, nextAudioOnly)
                            .build()
                        syncQualityAndAudioOnlyState()
                    }
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun showSleepTimerDialog(controller: MediaController) {
        val isTimerRunning = activeSleepMode != PlaybackService.MODE_OFF
        val options = if (isTimerRunning) {
            arrayOf("15 phút", "30 phút", "60 phút", "Hết video hiện tại", "Tắt hẹn giờ")
        } else {
            arrayOf("15 phút", "30 phút", "60 phút", "Hết video hiện tại")
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Hẹn giờ tắt nhạc")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> sendSleepTimerCommand(controller, PlaybackService.MODE_MINUTES, 15)
                    1 -> sendSleepTimerCommand(controller, PlaybackService.MODE_MINUTES, 30)
                    2 -> sendSleepTimerCommand(controller, PlaybackService.MODE_MINUTES, 60)
                    3 -> sendSleepTimerCommand(controller, PlaybackService.MODE_END_OF_VIDEO, 0)
                    4 -> sendSleepTimerCommand(controller, PlaybackService.MODE_OFF, 0)
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun sendSleepTimerCommand(controller: MediaController, mode: String, minutes: Int) {
        val args = Bundle().apply {
            putString(PlaybackService.EXTRA_TIMER_MODE, mode)
            putInt(PlaybackService.EXTRA_DURATION_MINUTES, minutes)
        }
        controller.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_SET_SLEEP_TIMER, Bundle.EMPTY),
            args
        )

        val message = when (mode) {
            PlaybackService.MODE_MINUTES -> "Sẽ tự tắt nhạc sau $minutes phút"
            PlaybackService.MODE_END_OF_VIDEO -> "Sẽ tắt nhạc khi hết video hiện tại"
            else -> "Đã tắt hẹn giờ"
        }
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    private fun syncSleepTimerUi(extras: Bundle) {
        val mode = extras.getString(PlaybackService.EXTRA_TIMER_MODE, PlaybackService.MODE_OFF)
        val remainingMs = extras.getLong(PlaybackService.EXTRA_REMAINING_MS, 0L)
        activeSleepMode = mode

        when (mode) {
            PlaybackService.MODE_MINUTES -> {
                tvSleepTimerLabel.text = formatDuration(remainingMs)
                tvSleepTimerLabel.setTextColor(requireContext().getColor(R.color.nine_pink_accent))
            }
            PlaybackService.MODE_END_OF_VIDEO -> {
                tvSleepTimerLabel.text = "Hết bài"
                tvSleepTimerLabel.setTextColor(requireContext().getColor(R.color.nine_pink_accent))
            }
            else -> {
                tvSleepTimerLabel.text = "Tắt"
                tvSleepTimerLabel.setTextColor(requireContext().getColor(R.color.text_primary))
            }
        }
    }

    private fun syncMetadata(metadata: MediaMetadata) {
        tvVideoTitle.text = metadata.title ?: "Đang phát nội dung"
        tvChannelName.text = metadata.artist ?: "Minh Nguyễn Premium"
    }

    private fun syncQualityAndAudioOnlyState() {
        val controller = (activity as? MainActivity)?.getMediaController() ?: return
        val isAudioOnly = controller.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO)

        audioOnlyOverlay.visibility = if (isAudioOnly) View.VISIBLE else View.GONE
        tvBackgroundAudioLabel.text = if (isAudioOnly) "Chỉ âm thanh" else "Luôn bật"

        val selectedRes = VideoQualityManager.getSelectedResolution(controller)
        tvQualityLabel.text = if (selectedRes != null) "${selectedRes}p" else "Tự động"
    }

    private fun updateSeekBarProgress() {
        val controller = (activity as? MainActivity)?.getMediaController() ?: return
        if (isUserSeeking) return

        val duration = controller.duration.coerceAtLeast(0L)
        val position = controller.currentPosition.coerceAtLeast(0L)

        tvCurrentTime.text = formatDuration(position)
        tvTotalTime.text = formatDuration(duration)

        if (duration > 0L) {
            seekBar.max = 1000
            seekBar.progress = ((position * 1000L) / duration).toInt().coerceIn(0, 1000)
        }
    }

    private fun formatDuration(ms: Long): String {
        val totalSeconds = ms / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }

    override fun onDestroyView() {
        progressHandler.removeCallbacks(progressRunnable)
        doubleTapSeekController?.release()
        doubleTapSeekController = null
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

        val mainActivity = activity as? MainActivity
        mainActivity?.onSessionExtrasUpdated = null
        val controller = mainActivity?.getMediaController()
        controller?.removeListener(playerListener)
        fullPlayerView.player = null

        mainActivity?.reattachMiniPlayer()
        super.onDestroyView()
    }
}
