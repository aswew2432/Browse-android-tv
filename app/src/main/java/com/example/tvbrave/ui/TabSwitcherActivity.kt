package com.example.tvbrave.ui

import android.os.Bundle
import android.widget.Button
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.tvbrave.R
import com.example.tvbrave.browser.Tab
import com.example.tvbrave.browser.TabManager
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Grid of open tabs. D-pad navigates; OK opens a tab; the close button on
 * each card closes it.
 */
class TabSwitcherActivity : AppCompatActivity() {

    private val viewModel: TabSwitcherViewModel by viewModels()
    private lateinit var adapter: TabAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tab_switcher)

        val recycler = findViewById<RecyclerView>(R.id.tab_grid)
        recycler.layoutManager = GridLayoutManager(this, 3)
        adapter = TabAdapter(
            onSelect = { tab ->
                viewModel.selectTab(tab.id)
                finish()
            },
            onClose = { tab -> viewModel.closeTab(tab.id) }
        )
        recycler.adapter = adapter

        findViewById<Button>(R.id.btn_new_tab).setOnClickListener {
            viewModel.newTab()
            finish()
        }
        findViewById<Button>(R.id.btn_close_tabs).setOnClickListener { finish() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.tabs.collect { tabs ->
                    adapter.submitList(tabs)
                    findViewById<Button>(R.id.btn_close_tabs).text =
                        getString(R.string.back_to_browsing)
                }
            }
        }
    }
}

class TabSwitcherViewModel(application: android.app.Application) : AndroidViewModel(application) {

    val tabs: StateFlow<List<Tab>> = TabManager.tabs

    fun newTab() {
        TabManager.createTab(getApplication<android.app.Application>(), null)
    }

    fun selectTab(id: String) {
        TabManager.selectTab(id)
    }

    fun closeTab(id: String) {
        TabManager.closeTab(id)
    }
}

class TabAdapter(
    private val onSelect: (Tab) -> Unit,
    private val onClose: (Tab) -> Unit
) : RecyclerView.Adapter<TabViewHolder>() {

    private var items: List<Tab> = emptyList()

    fun submitList(list: List<Tab>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): TabViewHolder {
        val view = android.view.LayoutInflater.from(parent.context)
            .inflate(R.layout.item_tab, parent, false)
        return TabViewHolder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: TabViewHolder, position: Int) {
        val tab = items[position]
        holder.bind(tab)
        holder.itemView.setOnClickListener { onSelect(tab) }
        holder.closeButton.setOnClickListener { onClose(tab) }
    }
}

class TabViewHolder(itemView: android.view.View) : RecyclerView.ViewHolder(itemView) {
    private val title: android.widget.TextView = itemView.findViewById(R.id.tab_title)
    private val url: android.widget.TextView = itemView.findViewById(R.id.tab_url)
    val closeButton: android.widget.ImageButton = itemView.findViewById(R.id.btn_close_tab)

    fun bind(tab: Tab) {
        title.text = tab.title.value
        url.text = tab.url.value
    }
}
