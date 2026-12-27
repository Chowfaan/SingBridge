package com.responseapi.singbridge

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

data class SubscriptionEntry(
    val id: Long,
    val url: String,
    val enabled: Boolean,
)

object SubscriptionStore {
    private const val PREFS = "cfg"
    private const val KEY = "subscriptions"
    private const val LEGACY_KEY = "sub_url"
    private val nextId = AtomicLong(1)

    fun newEntry(url: String = "", enabled: Boolean = true): SubscriptionEntry =
        SubscriptionEntry(nextId.getAndIncrement(), url, enabled)

    fun load(context: Context): List<SubscriptionEntry> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY, null)
        if (!stored.isNullOrBlank()) {
            val entries = runCatching { parse(stored) }.getOrNull()
            if (!entries.isNullOrEmpty()) {
                return entries
            }
        }
        val legacy = prefs.getString(LEGACY_KEY, null).orEmpty().trim()
        return listOf(newEntry(legacy))
    }

    fun save(context: Context, entries: List<SubscriptionEntry>) {
        val array = JSONArray()
        for (entry in entries) {
            array.put(
                JSONObject()
                    .put("url", entry.url)
                    .put("enabled", entry.enabled)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }

    fun selectedUrls(context: Context): List<String> =
        load(context)
            .asSequence()
            .filter { it.enabled && it.url.isNotBlank() }
            .map { it.url.trim() }
            .toList()

    private fun parse(raw: String): List<SubscriptionEntry> {
        val array = JSONArray(raw)
        val entries = ArrayList<SubscriptionEntry>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            entries.add(
                newEntry(
                    url = item.optString("url"),
                    enabled = item.optBoolean("enabled", true),
                )
            )
        }
        return entries
    }
}
