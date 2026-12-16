package com.example.tvbrave.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists the open-tab session so tabs can be restored on launch.
 */
object SessionStore {

    data class Session(
        val urls: List<String>,
        val currentIndex: Int
    )

    private const val PREFS_NAME = "tvbrave_session"
    private const val KEY_SESSION = "session_json"

    fun save(context: Context, urls: List<String>, currentIndex: Int) {
        val json = JSONObject()
        json.put("current", currentIndex)
        json.put("urls", JSONArray(urls))
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
                putString(KEY_SESSION, json.toString())
            }
    }

    fun load(context: Context): Session {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SESSION, null)
            ?: return Session(emptyList(), 0)
        return try {
            val json = JSONObject(raw)
            val array = json.getJSONArray("urls")
            val urls = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val url = array.getString(i)
                if (url.isNotBlank()) urls.add(url)
            }
            Session(urls, json.optInt("current", 0).coerceIn(0, (urls.size - 1).coerceAtLeast(0)))
        } catch (e: Exception) {
            Session(emptyList(), 0)
        }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit { clear() }
    }
}
