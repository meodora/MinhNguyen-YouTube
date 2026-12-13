package com.minhnguyentube.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.minhnguyentube.MainActivity
import com.minhnguyentube.R
import com.minhnguyentube.data.VideoRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class SearchFragment : Fragment(R.layout.fragment_search) {

    private lateinit var etSearchQuery: EditText
    private lateinit var btnClearSearch: ImageButton
    private lateinit var cardSuggestions: View
    private lateinit var suggestionAdapter: SearchSuggestionAdapter
    private lateinit var searchAdapter: VideoGlassAdapter

    private var searchJob: Job? = null
    private var autocompleteJob: Job? = null
    private var suppressAutocompleteOnce = false

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                selectSuggestionAndSearch(spokenText)
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        etSearchQuery = view.findViewById(R.id.et_search_query)
        btnClearSearch = view.findViewById(R.id.btn_clear_search)
        cardSuggestions = view.findViewById(R.id.card_search_suggestions)
        val btnVoice = view.findViewById<ImageButton>(R.id.btn_voice_search)
        val chipGroup = view.findViewById<ChipGroup>(R.id.chip_group_search_filter)
        val cardTop100Vn = view.findViewById<View>(R.id.card_top_100_vn)
        val rvSuggestions = view.findViewById<RecyclerView>(R.id.rv_search_suggestions)
        val rvSearchResults = view.findViewById<RecyclerView>(R.id.rv_search_results)

        suggestionAdapter = SearchSuggestionAdapter(
            items = emptyList(),
            onSuggestionClick = { keyword ->
                selectSuggestionAndSearch(keyword)
            },
            onFillQueryClick = { keyword ->
                etSearchQuery.setText(keyword)
                etSearchQuery.setSelection(keyword.length)
            },
            onLongClickHistory = { historyKeyword ->
                confirmDeleteHistoryItem(historyKeyword)
            }
        )
        rvSuggestions.adapter = suggestionAdapter

        searchAdapter = VideoGlassAdapter(
            items = emptyList(),
            onVideoClick = { item ->
                if (item.durationText == "KÊNH" || item.durationText == "PLAYLIST") {
                    Toast.makeText(requireContext(), "Đã chọn: ${item.title}", Toast.LENGTH_SHORT).show()
                } else {
                    (activity as? MainActivity)?.playVideo(item)
                }
            },
            onMoreClick = { video ->
                PlaylistPickerDialogHelper.showSaveToPlaylistDialog(requireContext(), video)
            }
        )
        rvSearchResults.adapter = searchAdapter

        etSearchQuery.doAfterTextChanged { editable ->
            val currentText = editable?.toString().orEmpty()
            btnClearSearch.visibility = if (currentText.isNotEmpty()) View.VISIBLE else View.GONE

            if (suppressAutocompleteOnce) {
                suppressAutocompleteOnce = false
                return@doAfterTextChanged
            }

            autocompleteJob?.cancel()
            if (currentText.isBlank()) {
                showRecentSearchSuggestions()
                return@doAfterTextChanged
            }

            autocompleteJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(300L)
                val remoteSuggestions = VideoRepository.fetchSearchSuggestions(currentText)
                if (!isAdded || !etSearchQuery.hasFocus()) return@launch

                if (remoteSuggestions.isEmpty()) {
                    cardSuggestions.visibility = View.GONE
                } else {
                    suggestionAdapter.updateSuggestions(
                        remoteSuggestions.map { SearchSuggestionItem(keyword = it, isHistory = false) }
                    )
                    cardSuggestions.visibility = View.VISIBLE
                }
            }
        }

        etSearchQuery.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus && etSearchQuery.text.isNullOrBlank()) {
                showRecentSearchSuggestions()
            } else if (!hasFocus) {
                cardSuggestions.visibility = View.GONE
            }
        }

        btnClearSearch.setOnClickListener {
            etSearchQuery.text?.clear()
            etSearchQuery.requestFocus()
            showRecentSearchSuggestions()
        }

        etSearchQuery.setOnEditorActionListener { textView, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                selectSuggestionAndSearch(textView.text.toString())
                true
            } else {
                false
            }
        }

        btnVoice.setOnClickListener {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("vi", "VN"))
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói tên bài hát hoặc video...")
            }
            voiceSearchLauncher.launch(intent)
        }

        chipGroup.setOnCheckedStateChangeListener { _, _ ->
            val currentQuery = etSearchQuery.text.toString()
            if (currentQuery.isNotBlank()) {
                performSearch(currentQuery, getSelectedFilterType())
            }
        }

        cardTop100Vn.setOnClickListener {
            cardSuggestions.visibility = View.GONE
            hideKeyboard(etSearchQuery)
            loadTop100VietnamMusic()
        }
    }

    private fun selectSuggestionAndSearch(keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return

        autocompleteJob?.cancel()
        suppressAutocompleteOnce = true
        etSearchQuery.setText(trimmed)
        etSearchQuery.setSelection(trimmed.length)
        cardSuggestions.visibility = View.GONE
        hideKeyboard(etSearchQuery)

        VideoRepository.saveRecentSearch(requireContext(), trimmed)
        performSearch(trimmed, getSelectedFilterType())
    }

    private fun showRecentSearchSuggestions() {
        val recentList = VideoRepository.getRecentSearches(requireContext())
        if (recentList.isEmpty()) {
            cardSuggestions.visibility = View.GONE
        } else {
            suggestionAdapter.updateSuggestions(
                recentList.map { SearchSuggestionItem(keyword = it, isHistory = true) }
            )
            cardSuggestions.visibility = View.VISIBLE
        }
    }

    private fun confirmDeleteHistoryItem(keyword: String) {
        AlertDialog.Builder(requireContext())
            .setTitle("Xóa khỏi lịch sử tìm kiếm?")
            .setMessage("Xóa từ khóa \"$keyword\" khỏi gợi ý tìm kiếm gần đây?")
            .setPositiveButton("Xóa") { _, _ ->
                VideoRepository.removeRecentSearch(requireContext(), keyword)
                showRecentSearchSuggestions()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun getSelectedFilterType(): String {
        val chipGroup = view?.findViewById<ChipGroup>(R.id.chip_group_search_filter)
        return when (chipGroup?.checkedChipId) {
            R.id.chip_channels -> "channel"
            R.id.chip_playlists -> "playlist"
            else -> "all"
        }
    }

    private fun performSearch(query: String, filterType: String) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) return

        searchJob?.cancel()
        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            val results = VideoRepository.searchVideos(
                query = trimmedQuery,
                filterType = filterType,
                maxResults = 25
            )
            searchAdapter.updateData(results)
            if (results.isEmpty() && isAdded) {
                Toast.makeText(requireContext(), "Không tìm thấy kết quả phù hợp", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadTop100VietnamMusic() {
        searchJob?.cancel()
        searchJob = viewLifecycleOwner.lifecycleScope.launch {
            Toast.makeText(requireContext(), "Đang tải BXH Nhạc Việt Nam...", Toast.LENGTH_SHORT).show()
            val topChart = VideoRepository.fetchVietnamMusicChart(maxResults = 50)
            searchAdapter.updateData(topChart)
        }
    }

    private fun hideKeyboard(view: View) {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }
}
