package com.minhnguyentube.player

import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import kotlin.math.abs

data class PlaybackSpeedOption(
    val label: String,
    val speed: Float
)

object PlaybackSpeedManager {

    val SPEED_OPTIONS = listOf(
        PlaybackSpeedOption(label = "0.5x", speed = 0.5f),
        PlaybackSpeedOption(label = "1x (Chuẩn)", speed = 1.0f),
        PlaybackSpeedOption(label = "1.25x", speed = 1.25f),
        PlaybackSpeedOption(label = "1.5x", speed = 1.5f),
        PlaybackSpeedOption(label = "2x", speed = 2.0f)
    )

    fun applySpeed(player: Player, speed: Float) {
        if (!player.isCommandAvailable(Player.COMMAND_SET_SPEED_AND_PITCH)) return
        player.playbackParameters = PlaybackParameters(speed)
    }

    fun getSelectedIndex(player: Player): Int {
        val currentSpeed = player.playbackParameters.speed
        val index = SPEED_OPTIONS.indexOfFirst { abs(it.speed - currentSpeed) < 0.01f }
        return if (index >= 0) index else 1
    }

    fun formatSpeedText(speed: Float): String {
        return if (speed % 1.0f == 0f) {
            "${speed.toInt()}x"
        } else {
            "${speed}x"
        }
    }
}
