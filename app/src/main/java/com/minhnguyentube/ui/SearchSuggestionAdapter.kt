package com.minhnguyentube.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.minhnguyentube.R

data class SearchSuggestionItem(
    val keyword: String,
    val isHistory: Boolean = false
)

class SearchSuggestionAdapter(
    private var items: List<SearchSuggestionItem>,
    private val onSuggestionClick: (String) -> Unit,
    private val onFillQueryClick: (String) -> Unit,
    private val onLongClickHistory: ((String) -> Unit)? = null
) : RecyclerView.Adapter<SearchSuggestionAdapter.SuggestionViewHolder>() {

    class SuggestionViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivType: ImageView = view.findViewById(R.id.iv_suggestion_type)
        val tvText: TextView = view.findViewById(R.id.tv_suggestion_text)
        val btnFill: ImageButton = view.findViewById(R.id.btn_fill_suggestion)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SuggestionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_search_suggestion, parent, false)
        return SuggestionViewHolder(view)
    }

    override fun onBindViewHolder(holder: SuggestionViewHolder, position: Int) {
        val item = items[position]
        holder.tvText.text = item.keyword
        holder.ivType.setImageResource(
            if (item.isHistory) android.R.drawable.ic_menu_recent_history
            else android.R.drawable.ic_menu_search
        )

        holder.itemView.setOnClickListener {
            onSuggestionClick(item.keyword)
        }

        holder.btnFill.setOnClickListener {
            onFillQueryClick(item.keyword)
        }

        holder.itemView.setOnLongClickListener {
            if (item.isHistory) {
                onLongClickHistory?.invoke(item.keyword)
                true
            } else {
                false
            }
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateSuggestions(newItems: List<SearchSuggestionItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
