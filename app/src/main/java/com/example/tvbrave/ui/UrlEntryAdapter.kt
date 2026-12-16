package com.example.tvbrave.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.tvbrave.R

/** Common list row model for bookmarks and history. */
data class UrlEntry(
    val id: Long,
    val url: String,
    val title: String
)

/**
 * Big 10-foot list rows: title + url, a delete button, and a click that
 * opens the entry.
 */
class UrlEntryAdapter(
    private val onDelete: (UrlEntry) -> Unit,
    private val onClick: (UrlEntry) -> Unit
) : RecyclerView.Adapter<UrlEntryViewHolder>() {

    private var items: List<UrlEntry> = emptyList()

    fun submitList(list: List<UrlEntry>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UrlEntryViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_url_entry, parent, false)
        return UrlEntryViewHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: UrlEntryViewHolder, position: Int) {
        val entry = items[position]
        holder.bind(entry)
        holder.itemView.setOnClickListener { onClick(entry) }
        holder.deleteButton.setOnClickListener { onDelete(entry) }
    }
}

class UrlEntryViewHolder(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {
    private val title: TextView = itemView.findViewById(R.id.entry_title)
    private val url: TextView = itemView.findViewById(R.id.entry_url)
    val deleteButton: ImageButton = itemView.findViewById(R.id.btn_entry_delete)

    fun bind(entry: UrlEntry) {
        title.text = entry.title
        url.text = entry.url
    }
}
