package com.minhnguyentube.service

import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.minhnguyentube.player.AudioEffectsManager

class PlaybackService : MediaSessionService() {

    companion object {
        const val ACTION_SET_SLEEP_TIMER = "com.minhnguyentube.action.SET_SLEEP_TIMER"
        const val EXTRA_TIMER_MODE = "extra_timer_mode"
        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        const val EXTRA_REMAINING_MS = "extra_remaining_ms"

        const val MODE_OFF = "off"
        const val MODE_MINUTES = "minutes"
        const val MODE_END_OF_VIDEO = "end_of_video"
    }

    private var mediaSession: MediaSession? = null
    private var sleepCountDownTimer: CountDownTimer? = null
    private var currentTimerMode: String = MODE_OFF
    private var remainingMillis: Long = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    private val servicePlayerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            AudioEffectsManager.attachToSession(audioSessionId)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (currentTimerMode == MODE_END_OF_VIDEO &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                triggerSleepStop(withFadeOut = false)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (currentTimerMode == MODE_END_OF_VIDEO && playbackState == Player.STATE_ENDED) {
                triggerSleepStop(withFadeOut = false)
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = SessionCommands.Builder()
                .add(SessionCommand(ACTION_SET_SLEEP_TIMER, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_SET_SLEEP_TIMER) {
                val mode = args.getString(EXTRA_TIMER_MODE, MODE_OFF)
                val minutes = args.getInt(EXTRA_DURATION_MINUTES, 0)
                configureSleepTimer(mode, minutes)
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    override fun onCreate() {
        super.onCreate()
        AudioEffectsManager.init(this)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            AudioEffectsManager.attachToSession(player.audioSessionId)
        }

        player.addListener(servicePlayerListener)

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(sessionCallback)
            .build()

        broadcastTimerState()
    }

    private fun configureSleepTimer(mode: String, minutes: Int) {
        sleepCountDownTimer?.cancel()
        sleepCountDownTimer = null
        currentTimerMode = mode

        when (mode) {
            MODE_MINUTES -> {
                val totalMs = minutes * 60_000L
                remainingMillis = totalMs
                broadcastTimerState()

                sleepCountDownTimer = object : CountDownTimer(totalMs, 1_000L) {
                    override fun onTick(millisUntilFinished: Long) {
                        remainingMillis = millisUntilFinished
                        broadcastTimerState()
                    }

                    override fun onFinish() {
                        triggerSleepStop(withFadeOut = true)
                    }
                }.start()
            }

            MODE_END_OF_VIDEO -> {
                remainingMillis = 0L
                broadcastTimerState()
            }

            else -> {
                currentTimerMode = MODE_OFF
                remainingMillis = 0L
                broadcastTimerState()
            }
        }
    }

    private fun triggerSleepStop(withFadeOut: Boolean) {
        val player = mediaSession?.player ?: return
        currentTimerMode = MODE_OFF
        remainingMillis = 0L
        broadcastTimerState()

        if (!withFadeOut || !player.isPlaying) {
            player.pause()
            return
        }

        val steps = 10
        val stepIntervalMs = 200L
        for (i in 1..steps) {
            mainHandler.postDelayed({
                if (i < steps) {
                    player.volume = (1.0f - i.toFloat() / steps).coerceAtLeast(0.05f)
                } else {
                    player.pause()
                    player.volume = 1.0f
                }
            }, i * stepIntervalMs)
        }
    }

    private fun broadcastTimerState() {
        val extras = Bundle().apply {
            putString(EXTRA_TIMER_MODE, currentTimerMode)
            putLong(EXTRA_REMAINING_MS, remainingMillis)
        }
        mediaSession?.setSessionExtras(extras)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        sleepCountDownTimer?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        AudioEffectsManager.release()
        mediaSession?.run {
            player.removeListener(servicePlayerListener)
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
