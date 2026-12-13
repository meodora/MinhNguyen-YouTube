package com.minhnguyentube.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.annotation.RequiresApi

object PipHelper {

    const val ACTION_PIP_CONTROL = "com.minhnguyentube.ACTION_PIP_CONTROL"
    const val EXTRA_CONTROL_TYPE = "extra_control_type"

    const val CONTROL_PLAY_PAUSE = 1
    const val CONTROL_REWIND_10S = 2
    const val CONTROL_FORWARD_10S = 3

    fun isPipSupported(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPipParams(
        context: Context,
        isPlaying: Boolean,
        autoEnterEnabled: Boolean,
        videoWidth: Int = 16,
        videoHeight: Int = 9,
        sourceRectHint: Rect? = null
    ): PictureInPictureParams {
        val safeRatio = calculateSafeAspectRatio(videoWidth, videoHeight)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(safeRatio)
            .setActions(buildRemoteActions(context, isPlaying))

        if (sourceRectHint != null && !sourceRectHint.isEmpty) {
            builder.setSourceRectHint(sourceRectHint)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }

        return builder.build()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildRemoteActions(context: Context, isPlaying: Boolean): List<RemoteAction> {
        val rewindAction = createRemoteAction(
            context = context,
            iconRes = android.R.drawable.ic_media_rew,
            title = "Lùi 10 giây",
            controlType = CONTROL_REWIND_10S,
            requestCode = 101
        )

        val playPauseAction = createRemoteAction(
            context = context,
            iconRes = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            title = if (isPlaying) "Tạm dừng" else "Phát",
            controlType = CONTROL_PLAY_PAUSE,
            requestCode = 102
        )

        val forwardAction = createRemoteAction(
            context = context,
            iconRes = android.R.drawable.ic_media_ff,
            title = "Tới 10 giây",
            controlType = CONTROL_FORWARD_10S,
            requestCode = 103
        )

        return listOf(rewindAction, playPauseAction, forwardAction)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createRemoteAction(
        context: Context,
        iconRes: Int,
        title: String,
        controlType: Int,
        requestCode: Int
    ): RemoteAction {
        val intent = Intent(ACTION_PIP_CONTROL).apply {
            setPackage(context.packageName)
            putExtra(EXTRA_CONTROL_TYPE, controlType)
        }

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, flags)
        val icon = Icon.createWithResource(context, iconRes)
        return RemoteAction(icon, title, title, pendingIntent)
    }

    private fun calculateSafeAspectRatio(width: Int, height: Int): Rational {
        if (width <= 0 || height <= 0) return Rational(16, 9)
        val rawRatio = width.toFloat() / height.toFloat()
        return when {
            rawRatio > 2.35f -> Rational(235, 100)
            rawRatio < 0.45f -> Rational(45, 100)
            else -> Rational(width, height)
        }
    }
}
