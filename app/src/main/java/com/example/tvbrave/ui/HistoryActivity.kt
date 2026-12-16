package com.example.tvbrave.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.tvbrave.R
import com.example.tvbrave.browser.TabManager
import com.example.tvbrave.data.db.AppDatabase
import com.example.tvbrave.data.db.HistoryEntry
import com.example.tvbrave.data.repository.HistoryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Browsing history (most recent 500 entries).
 */
class HistoryActivity : AppCompatActivity() {

    private val viewModel: HistoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_list)

        findViewById<TextView>(R.id.list_title).setText(R.string.history)
        val recycler = findViewById<RecyclerView>(R.id.list_recycler)
        recycler.layoutManager = LinearLayoutManager(this)

        val adapter = UrlEntryAdapter(
            onDelete = { entry -> viewModel.deleteById(entry.id) },
            onClick = { entry -> openAndFinish(entry.url) }
        )
        recycler.adapter = adapter

        findViewById<Button>(R.id.btn_list_back).setOnClickListener { finish() }
        findViewById<Button>(R.id.btn_list_clear).apply {
            setText(R.string.clear_history)
            setOnClickListener { viewModel.clear() }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.entries.collect { list ->
                    adapter.submitList(list.map { UrlEntry(it.id, it.url, it.title) })
                    findViewById<TextView>(R.id.list_empty).visibility =
                        if (list.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    private fun openAndFinish(url: String) {
        TabManager.createTab(this, url)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

class HistoryViewModel(application: android.app.Application) : AndroidViewModel(application) {
    private val repository = HistoryRepository(AppDatabase.get(application).historyDao())

    val entries: StateFlow<List<HistoryEntry>> =
        repository.observeRecent()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun delete(entry: HistoryEntry) {
        viewModelScope.launch { repository.delete(entry) }
    }

    fun deleteById(id: Long) {
        viewModelScope.launch {
            val entry = entries.value.firstOrNull { it.id == id } ?: return@launch
            repository.delete(entry)
        }
    }

    fun clear() {
        viewModelScope.launch { repository.clear() }
    }
}
