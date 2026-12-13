package com.minhnguyentube.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks

data class VideoQualityOption(
    val label: String,
    val resolution: Int?,
    val isSupported: Boolean,
    val override: TrackSelectionOverride? = null
)

object VideoQualityManager {

    private val TARGET_RESOLUTIONS = listOf(1080, 720, 480)

    fun getQualityOptions(player: Player): List<VideoQualityOption> {
        val tracks = player.currentTracks
        val resolutionTrackMap = mutableMapOf<Int, Pair<Tracks.Group, MutableList<Int>>>()

        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_VIDEO) continue

            for (trackIndex in 0 until group.length) {
                if (!group.isTrackSupported(trackIndex)) continue

                val format = group.getTrackFormat(trackIndex)
                if (format.width <= 0 || format.height <= 0) continue

                val shortSide = minOf(format.width, format.height)
                val matchedTier = mapToStandardTier(shortSide)

                if (matchedTier in TARGET_RESOLUTIONS) {
                    val entry = resolutionTrackMap.getOrPut(matchedTier) {
                        group to mutableListOf()
                    }
                    if (entry.first == group) {
                        entry.second.add(trackIndex)
                    }
                }
            }
        }

        val options = mutableListOf<VideoQualityOption>()

        for (res in TARGET_RESOLUTIONS) {
            val trackInfo = resolutionTrackMap[res]
            if (trackInfo != null) {
                val override = TrackSelectionOverride(trackInfo.first.mediaTrackGroup, trackInfo.second)
                options.add(
                    VideoQualityOption(
                        label = "${res}p",
                        resolution = res,
                        isSupported = true,
                        override = override
                    )
                )
            } else {
                options.add(
                    VideoQualityOption(
                        label = "${res}p (Không khả dụng)",
                        resolution = res,
                        isSupported = false,
                        override = null
                    )
                )
            }
        }

        val activeResText = getCurrentPlayingResolution(player)?.let { " (${it}p)" } ?: ""
        options.add(
            VideoQualityOption(
                label = "Tự động$activeResText",
                resolution = null,
                isSupported = true,
                override = null
            )
        )

        return options
    }

    fun applyQuality(player: Player, option: VideoQualityOption) {
        if (!option.isSupported) return

        val builder = player.trackSelectionParameters.buildUpon()

        if (option.resolution == null || option.override == null) {
            builder
                .clearVideoSizeConstraints()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        } else {
            builder
                .clearVideoSizeConstraints()
                .setOverrideForType(option.override)
        }

        player.trackSelectionParameters = builder.build()
    }

    fun getSelectedResolution(player: Player): Int? {
        val videoOverrides = player.trackSelectionParameters.overrides.values
            .filter { it.mediaTrackGroup.type == C.TRACK_TYPE_VIDEO }

        val firstOverride = videoOverrides.firstOrNull() ?: return null
        val trackIndex = firstOverride.trackIndices.firstOrNull() ?: return null
        val format = firstOverride.mediaTrackGroup.getFormat(trackIndex)

        if (format.width <= 0 || format.height <= 0) return null
        return mapToStandardTier(minOf(format.width, format.height))
    }

    private fun getCurrentPlayingResolution(player: Player): Int? {
        val size = player.videoSize
        if (size.width <= 0 || size.height <= 0) return null
        return mapToStandardTier(minOf(size.width, size.height))
    }

    private fun mapToStandardTier(shortSide: Int): Int {
        return when (shortSide) {
            in 1000..1150 -> 1080
            in 680..760 -> 720
            in 440..520 -> 480
            else -> shortSide
        }
    }
}
