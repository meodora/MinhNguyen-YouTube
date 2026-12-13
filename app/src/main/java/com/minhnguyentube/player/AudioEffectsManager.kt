package com.minhnguyentube.player

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.media3.common.C
import java.util.Locale

object AudioEffectsManager {

    private const val PREF_NAME = "9tube_storage"
    private const val KEY_EFFECTS_ENABLED = "eq_effects_enabled"
    private const val KEY_SELECTED_PRESET = "eq_selected_preset"
    private const val KEY_BASS_STRENGTH = "eq_bass_strength"
    private const val KEY_CUSTOM_BAND_PREFIX = "eq_custom_band_"

    private var appContext: Context? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var currentSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        if (audioSessionId == currentSessionId && equalizer != null && bassBoost != null) return

        releaseEffectsOnly()
        currentSessionId = audioSessionId

        try {
            equalizer = Equalizer(0, audioSessionId)
            bassBoost = BassBoost(0, audioSessionId)
            appContext?.let { applySavedSettings(it) }
        } catch (_: Exception) {
            releaseEffectsOnly()
        }
    }

    fun isAvailable(): Boolean = equalizer != null

    fun isEffectsEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_EFFECTS_ENABLED, true)
    }

    fun setEffectsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_EFFECTS_ENABLED, enabled)
            .apply()

        try {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled
        } catch (_: Exception) {
        }
    }

    fun getBandCount(): Int = equalizer?.numberOfBands?.toInt() ?: 5

    fun getBandLevelRange(): Pair<Short, Short> {
        val range = equalizer?.bandLevelRange
        return if (range != null && range.size >= 2) {
            range[0] to range[1]
        } else {
            (-1500).toShort() to 1500.toShort()
        }
    }

    fun getBandFrequencyLabel(bandIndex: Int): String {
        val eq = equalizer ?: return when (bandIndex) {
            0 -> "60 Hz"
            1 -> "230 Hz"
            2 -> "910 Hz"
            3 -> "3.6 kHz"
            else -> "14 kHz"
        }
        val centerFreqHz = eq.getCenterFreq(bandIndex.toShort()) / 1000
        return if (centerFreqHz >= 1000) {
            String.format(Locale.US, "%.1f kHz", centerFreqHz / 1000f)
        } else {
            "$centerFreqHz Hz"
        }
    }

    fun getBandLevel(bandIndex: Int): Short {
        return try {
            equalizer?.getBandLevel(bandIndex.toShort()) ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun setCustomBandLevel(context: Context, bandIndex: Int, levelMb: Short) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("$KEY_CUSTOM_BAND_PREFIX$bandIndex", levelMb.toInt())
            .putInt(KEY_SELECTED_PRESET, -1)
            .apply()

        try {
            equalizer?.setBandLevel(bandIndex.toShort(), levelMb)
        } catch (_: Exception) {
        }
    }

    fun getDevicePresets(): List<String> {
        val eq = equalizer ?: return emptyList()
        val count = eq.numberOfPresets.toInt()
        return List(count) { index ->
            eq.getPresetName(index.toShort())
        }
    }

    fun getSelectedPresetIndex(context: Context): Int {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_SELECTED_PRESET, 0)
    }

    fun applyPreset(context: Context, presetIndex: Int) {
        val eq = equalizer ?: return
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        try {
            if (presetIndex in 0 until eq.numberOfPresets.toInt()) {
                eq.usePreset(presetIndex.toShort())
                val editor = prefs.edit().putInt(KEY_SELECTED_PRESET, presetIndex)
                for (i in 0 until eq.numberOfBands.toInt()) {
                    editor.putInt("$KEY_CUSTOM_BAND_PREFIX$i", eq.getBandLevel(i.toShort()).toInt())
                }
                editor.apply()
            }
        } catch (_: Exception) {
        }
    }

    fun getBassBoostStrength(context: Context): Short {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_BASS_STRENGTH, 0)
            .coerceIn(0, 1000)
            .toShort()
    }

    fun setBassBoostStrength(context: Context, strength: Short) {
        val safeStrength = strength.toInt().coerceIn(0, 1000).toShort()
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_BASS_STRENGTH, safeStrength.toInt())
            .apply()

        try {
            bassBoost?.let { bass ->
                if (bass.strengthSupported) {
                    bass.setStrength(safeStrength)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun resetAll(context: Context) {
        val bandCount = getBandCount()
        val editor = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
        editor.putBoolean(KEY_EFFECTS_ENABLED, true)
        editor.putInt(KEY_SELECTED_PRESET, -1)
        editor.putInt(KEY_BASS_STRENGTH, 0)

        for (i in 0 until bandCount) {
            editor.putInt("$KEY_CUSTOM_BAND_PREFIX$i", 0)
            try {
                equalizer?.setBandLevel(i.toShort(), 0)
            } catch (_: Exception) {
            }
        }
        editor.apply()

        try {
            equalizer?.enabled = true
            bassBoost?.enabled = true
            if (bassBoost?.strengthSupported == true) {
                bassBoost?.setStrength(0)
            }
        } catch (_: Exception) {
        }
    }

    private fun applySavedSettings(context: Context) {
        val enabled = isEffectsEnabled(context)
        val presetIndex = getSelectedPresetIndex(context)
        val bassStrength = getBassBoostStrength(context)
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

        try {
            equalizer?.let { eq ->
                eq.enabled = enabled
                if (presetIndex in 0 until eq.numberOfPresets.toInt()) {
                    eq.usePreset(presetIndex.toShort())
                } else {
                    for (i in 0 until eq.numberOfBands.toInt()) {
                        val savedMb = prefs.getInt("$KEY_CUSTOM_BAND_PREFIX$i", 0).toShort()
                        eq.setBandLevel(i.toShort(), savedMb)
                    }
                }
            }

            bassBoost?.let { bass ->
                bass.enabled = enabled
                if (bass.strengthSupported) {
                    bass.setStrength(bassStrength)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseEffectsOnly() {
        try {
            equalizer?.release()
        } catch (_: Exception) {
        }
        try {
            bassBoost?.release()
        } catch (_: Exception) {
        }
        equalizer = null
        bassBoost = null
    }

    fun release() {
        releaseEffectsOnly()
        currentSessionId = C.AUDIO_SESSION_ID_UNSET
    }
}
