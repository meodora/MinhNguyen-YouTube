package com.minhnguyentube.ui

import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.minhnguyentube.R
import com.minhnguyentube.player.AudioEffectsManager
import java.util.Locale

object EqualizerDialogHelper {

    private const val CHIP_ID_CUSTOM = 9999

    fun show(context: Context) {
        if (!AudioEffectsManager.isAvailable()) {
            Toast.makeText(
                context,
                "Hãy phát một bài hát hoặc video để kích hoạt Equalizer",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val dialog = BottomSheetDialog(context)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_equalizer, null)
        dialog.setContentView(view)

        val switchEnable = view.findViewById<SwitchCompat>(R.id.switch_eq_enable)
        val btnReset = view.findViewById<TextView>(R.id.btn_eq_reset)
        val chipGroupPresets = view.findViewById<ChipGroup>(R.id.chip_group_eq_presets)
        val containerBands = view.findViewById<LinearLayout>(R.id.container_eq_bands)
        val tvBassPercent = view.findViewById<TextView>(R.id.tv_bass_boost_percent)
        val seekBarBass = view.findViewById<SeekBar>(R.id.seekbar_bass_boost)
        val btnDone = view.findViewById<Button>(R.id.btn_eq_done)

        val bandSeekBars = mutableListOf<SeekBar>()
        val bandDbLabels = mutableListOf<TextView>()
        val (minMb, maxMb) = AudioEffectsManager.getBandLevelRange()
        val totalRange = (maxMb - minMb).coerceAtLeast(1)

        var isProgrammaticUpdate = false

        fun formatDb(levelMb: Short): String {
            val db = levelMb / 100f
            return if (db > 0f) {
                String.format(Locale.US, "+%.1f dB", db)
            } else {
                String.format(Locale.US, "%.1f dB", db)
            }
        }

        fun setControlsInteractive(enabled: Boolean) {
            val alpha = if (enabled) 1.0f else 0.45f
            containerBands.alpha = alpha
            seekBarBass.isEnabled = enabled
            bandSeekBars.forEach { it.isEnabled = enabled }
            for (i in 0 until chipGroupPresets.childCount) {
                chipGroupPresets.getChildAt(i).isEnabled = enabled
            }
        }

        fun syncBandSlidersFromEngine() {
            isProgrammaticUpdate = true
            for (i in bandSeekBars.indices) {
                val levelMb = AudioEffectsManager.getBandLevel(i)
                bandSeekBars[i].progress = (levelMb - minMb).coerceIn(0, totalRange)
                bandDbLabels[i].text = formatDb(levelMb)
            }
            isProgrammaticUpdate = false
        }

        val bandCount = AudioEffectsManager.getBandCount()
        for (i in 0 until bandCount) {
            val row = LayoutInflater.from(context)
                .inflate(R.layout.item_equalizer_band, containerBands, false)
            val tvFreq = row.findViewById<TextView>(R.id.tv_band_freq)
            val seekBar = row.findViewById<SeekBar>(R.id.seekbar_band_level)
            val tvDb = row.findViewById<TextView>(R.id.tv_band_db)

            tvFreq.text = AudioEffectsManager.getBandFrequencyLabel(i)
            seekBar.max = totalRange

            val currentMb = AudioEffectsManager.getBandLevel(i)
            seekBar.progress = (currentMb - minMb).coerceIn(0, totalRange)
            tvDb.text = formatDb(currentMb)

            seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser || isProgrammaticUpdate) return
                    val newLevelMb = (progress + minMb).toShort()
                    tvDb.text = formatDb(newLevelMb)
                    AudioEffectsManager.setCustomBandLevel(context, i, newLevelMb)

                    if (chipGroupPresets.checkedChipId != CHIP_ID_CUSTOM) {
                        isProgrammaticUpdate = true
                        chipGroupPresets.check(CHIP_ID_CUSTOM)
                        isProgrammaticUpdate = false
                    }
                }

                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })

            bandSeekBars.add(seekBar)
            bandDbLabels.add(tvDb)
            containerBands.addView(row)
        }

        fun createPresetChip(chipId: Int, label: String): Chip {
            return Chip(context).apply {
                id = chipId
                text = label
                isCheckable = true
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                chipBackgroundColor = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.glass_card_bg)
                )
                chipStrokeColor = ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.glass_card_stroke)
                )
                chipStrokeWidth = resources.displayMetrics.density * 1f
            }
        }

        chipGroupPresets.addView(createPresetChip(CHIP_ID_CUSTOM, "Tùy chỉnh"))
        val presets = AudioEffectsManager.getDevicePresets()
        presets.forEachIndexed { index, presetName ->
            chipGroupPresets.addView(createPresetChip(index, presetName))
        }

        val savedPreset = AudioEffectsManager.getSelectedPresetIndex(context)
        isProgrammaticUpdate = true
        if (savedPreset in presets.indices) {
            chipGroupPresets.check(savedPreset)
        } else {
            chipGroupPresets.check(CHIP_ID_CUSTOM)
        }
        isProgrammaticUpdate = false

        chipGroupPresets.setOnCheckedStateChangeListener { _, checkedIds ->
            if (isProgrammaticUpdate) return@setOnCheckedStateChangeListener
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            if (checkedId != CHIP_ID_CUSTOM) {
                AudioEffectsManager.applyPreset(context, checkedId)
                syncBandSlidersFromEngine()
            }
        }

        val initialBass = AudioEffectsManager.getBassBoostStrength(context)
        seekBarBass.progress = initialBass.toInt()
        tvBassPercent.text = "${(initialBass * 100) / 1000}%"

        seekBarBass.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                tvBassPercent.text = "${(progress * 100) / 1000}%"
                if (fromUser) {
                    AudioEffectsManager.setBassBoostStrength(context, progress.toShort())
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val initialEnabled = AudioEffectsManager.isEffectsEnabled(context)
        switchEnable.isChecked = initialEnabled
        setControlsInteractive(initialEnabled)

        switchEnable.setOnCheckedChangeListener { _, isChecked ->
            AudioEffectsManager.setEffectsEnabled(context, isChecked)
            setControlsInteractive(isChecked)
        }

        btnReset.setOnClickListener {
            AudioEffectsManager.resetAll(context)
            switchEnable.isChecked = true
            setControlsInteractive(true)
            isProgrammaticUpdate = true
            chipGroupPresets.check(CHIP_ID_CUSTOM)
            seekBarBass.progress = 0
            tvBassPercent.text = "0%"
            isProgrammaticUpdate = false
            syncBandSlidersFromEngine()
        }

        btnDone.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
