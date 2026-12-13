package com.minhnguyentube.ui

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Player

class DoubleTapSeekController(
    private val targetView: View,
    private val player: Player,
    private val leftOverlay: View,
    private val leftIcon: ImageView,
    private val leftLabel: TextView,
    private val rightOverlay: View,
    private val rightIcon: ImageView,
    private val rightLabel: TextView,
    private val seekStepMs: Long = 10_000L,
    private val onSingleTap: (() -> Unit)? = null
) {

    private val handler = Handler(Looper.getMainLooper())
    private var accumulatedBackwardSec = 0
    private var accumulatedForwardSec = 0
    private var lastDirection: Direction? = null

    private enum class Direction { LEFT, RIGHT }

    private val hideOverlayRunnable = Runnable {
        accumulatedBackwardSec = 0
        accumulatedForwardSec = 0
        lastDirection = null
        fadeOutOverlay(leftOverlay)
        fadeOutOverlay(rightOverlay)
    }

    private val gestureDetector = GestureDetector(
        targetView.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                onSingleTap?.invoke()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                handleTapAction(e.x)
                return true
            }

            override fun onDoubleTapEvent(e: MotionEvent): Boolean {
                if (e.action == MotionEvent.ACTION_UP && lastDirection != null) {
                    handleTapAction(e.x)
                    return true
                }
                return super.onDoubleTapEvent(e)
            }
        }
    )

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        targetView.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
        }
    }

    fun release() {
        handler.removeCallbacks(hideOverlayRunnable)
        targetView.setOnTouchListener(null)
    }

    private fun handleTapAction(touchX: Float) {
        if (!player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) return

        val isLeftSide = touchX < (targetView.width / 2f)
        val stepSeconds = (seekStepMs / 1000L).toInt()

        if (isLeftSide) {
            if (lastDirection != Direction.LEFT) {
                accumulatedBackwardSec = 0
                fadeOutOverlay(rightOverlay)
            }
            lastDirection = Direction.LEFT
            accumulatedBackwardSec += stepSeconds

            val newPosition = (player.currentPosition - seekStepMs).coerceAtLeast(0L)
            player.seekTo(newPosition)

            leftLabel.text = "-${accumulatedBackwardSec} giây"
            animateFeedback(leftOverlay, leftIcon, isForward = false)
        } else {
            if (lastDirection != Direction.RIGHT) {
                accumulatedForwardSec = 0
                fadeOutOverlay(leftOverlay)
            }
            lastDirection = Direction.RIGHT
            accumulatedForwardSec += stepSeconds

            val duration = player.duration
            val newPosition = if (duration != C.TIME_UNSET && duration > 0L) {
                (player.currentPosition + seekStepMs).coerceAtMost(duration)
            } else {
                player.currentPosition + seekStepMs
            }
            player.seekTo(newPosition)

            rightLabel.text = "+${accumulatedForwardSec} giây"
            animateFeedback(rightOverlay, rightIcon, isForward = true)
        }

        handler.removeCallbacks(hideOverlayRunnable)
        handler.postDelayed(hideOverlayRunnable, 650L)
    }

    private fun animateFeedback(overlay: View, icon: ImageView, isForward: Boolean) {
        overlay.animate().cancel()
        if (overlay.visibility != View.VISIBLE) {
            overlay.visibility = View.VISIBLE
            overlay.alpha = 0f
            overlay.scaleX = 0.92f
            overlay.scaleY = 0.92f
        }

        overlay.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(160L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        val shiftPx = if (isForward) 14f else -14f
        icon.animate().cancel()
        icon.translationX = 0f
        icon.animate()
            .translationX(shiftPx)
            .setDuration(140L)
            .withEndAction {
                icon.animate().translationX(0f).setDuration(140L).start()
            }
            .start()
    }

    private fun fadeOutOverlay(overlay: View) {
        if (overlay.visibility != View.VISIBLE) return
        overlay.animate().cancel()
        overlay.animate()
            .alpha(0f)
            .setDuration(220L)
            .withEndAction {
                overlay.visibility = View.GONE
            }
            .start()
    }
}
