package com.minhnguyentube.ui

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import coil.load
import com.minhnguyentube.R
import com.minhnguyentube.data.VideoItem
import com.minhnguyentube.data.WatchHistoryManager

class ResumePlaybackDialogFragment(
    private val video: VideoItem,
    private val onPlayAction: (video: VideoItem, startFromBeginning: Boolean) -> Unit
) : DialogFragment() {

    private var countDownTimer: CountDownTimer? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        return super.onCreateDialog(savedInstanceState).apply {
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.dialog_resume_playback, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val btnClose = view.findViewById<ImageButton>(R.id.btn_close_popup)
        val ivThumb = view.findViewById<ImageView>(R.id.iv_popup_thumbnail)
        val tvTitle = view.findViewById<TextView>(R.id.tv_popup_video_title)
        val tvMeta = view.findViewById<TextView>(R.id.tv_popup_video_meta)
        val tvDuration = view.findViewById<TextView>(R.id.tv_popup_duration)
        val btnRestart = view.findViewById<Button>(R.id.btn_play_from_start)
        val btnContinue = view.findViewById<Button>(R.id.btn_continue_watching)
        val cbSkip = view.findViewById<CheckBox>(R.id.cb_skip_popup)

        tvTitle.text = video.title
        tvMeta.text = "${video.channelName} • ${video.viewsAndTime}"
        tvDuration.text = video.durationText
        ivThumb.load(video.thumbnailUrl.ifBlank { null }) {
            crossfade(250)
            placeholder(android.R.drawable.ic_media_play)
            error(android.R.drawable.ic_media_play)
        }

        cbSkip.setOnCheckedChangeListener { _, isChecked ->
            WatchHistoryManager.setSkipAutoResumePopup(requireContext(), isChecked)
        }

        btnClose.setOnClickListener {
            dismiss()
        }

        btnRestart.setOnClickListener {
            countDownTimer?.cancel()
            onPlayAction(video, true)
            dismiss()
        }

        btnContinue.setOnClickListener {
            countDownTimer?.cancel()
            onPlayAction(video, false)
            dismiss()
        }

        countDownTimer = object : CountDownTimer(12_000L, 1_000L) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsLeft = (millisUntilFinished / 1000L) + 1
                btnContinue.text = "Thưởng thức tiếp $secondsLeft"
            }

            override fun onFinish() {
                if (isAdded) {
                    onPlayAction(video, false)
                    dismiss()
                }
            }
        }.start()
    }

    override fun onDestroyView() {
        countDownTimer?.cancel()
        super.onDestroyView()
    }
}
