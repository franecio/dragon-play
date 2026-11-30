package com.dragon.play

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CatalogItem(
    val id: String,
    val title: String,
    val type: String,
    val url: String,
    val source: String,
    val desc: String,
    val web: Boolean = false,
    val custom: Boolean = false
) {
    fun typeLabel(): String = when (type) {
        "movie" -> "FILME"
        "series" -> "SÉRIE"
        "anime" -> "ANIME"
        "novel" -> "NOVEL"
        else -> "MÍDIA"
    }
}

class CatalogStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("dragon_play", Context.MODE_PRIVATE)
    private val bundled: List<CatalogItem> by lazy { loadBundled() }
    private val favorites: MutableSet<String> by lazy { loadFavorites().toMutableSet() }

    private fun loadBundled(): List<CatalogItem> {
        return try {
            val text = context.assets.open("catalog.json").bufferedReader().use { it.readText() }
            val arr = JSONArray(text)
            (0 until arr.length()).map { parse(arr.getJSONObject(it), false) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parse(o: JSONObject, custom: Boolean): CatalogItem {
        return CatalogItem(
            id = o.optString("id", UUID.randomUUID().toString()),
            title = o.optString("title", "Sem título"),
            type = o.optString("type", "movie"),
            url = o.optString("url", ""),
            source = o.optString("source", "Local"),
            desc = o.optString("desc", ""),
            web = o.optBoolean("web", false),
            custom = custom
        )
    }

    private fun customItems(): List<CatalogItem> {
        val raw = prefs.getString("custom_items", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { parse(arr.getJSONObject(it), true) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCustom(items: List<CatalogItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("type", item.type)
                put("url", item.url)
                put("source", item.source)
                put("desc", item.desc)
                put("web", item.web)
            })
        }
        prefs.edit().putString("custom_items", arr.toString()).apply()
    }

    private fun loadFavorites(): Set<String> {
        val raw = prefs.getString("favorites", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun saveFavorites() {
        prefs.edit().putString("favorites", JSONArray(favorites.toList()).toString()).apply()
    }

    fun all(): List<CatalogItem> = customItems() + bundled

    fun query(type: String?, text: String, favoritesOnly: Boolean, mineOnly: Boolean): List<CatalogItem> {
        val term = text.trim().lowercase()
        return all().filter { item ->
            val okType = type == null || item.type == type
            val okFav = !favoritesOnly || favorites.contains(item.id)
            val okMine = !mineOnly || item.custom
            val okText = term.isEmpty() || item.title.lowercase().contains(term) ||
                item.desc.lowercase().contains(term) || item.source.lowercase().contains(term)
            okType && okFav && okMine && okText
        }
    }

    fun isFavorite(id: String): Boolean = favorites.contains(id)

    fun toggleFavorite(id: String): Boolean {
        val now = if (favorites.contains(id)) {
            favorites.remove(id); false
        } else {
            favorites.add(id); true
        }
        saveFavorites()
        return now
    }

    fun addCustom(title: String, url: String, type: String, desc: String, source: String = "Adicionado por mim") {
        val item = CatalogItem(
            id = "custom-" + UUID.randomUUID().toString().take(8),
            title = title, type = type, url = url,
            source = source, desc = desc,
            web = url.startsWith("http") && !looksMedia(url),
            custom = true
        )
        val current = customItems().toMutableList()
        current.add(0, item)
        saveCustom(current)
    }

    fun removeCustom(id: String) {
        saveCustom(customItems().filterNot { it.id == id })
        favorites.remove(id)
        saveFavorites()
    }

    fun saveProgress(id: String, value: Long) {
        val obj = try {
            JSONObject(prefs.getString("progress", "{}") ?: "{}")
        } catch (_: Exception) { JSONObject() }
        obj.put(id, value)
        prefs.edit().putString("progress", obj.toString()).apply()
    }

    fun progress(id: String): Long {
        return try {
            JSONObject(prefs.getString("progress", "{}") ?: "{}").optLong(id, 0L)
        } catch (_: Exception) { 0L }
    }

    private fun looksMedia(url: String): Boolean {
        val clean = url.substringBefore('?').lowercase()
        return clean.endsWith(".mp4") || clean.endsWith(".m3u8") ||
            clean.endsWith(".mkv") || clean.endsWith(".webm") ||
            clean.endsWith(".mp3") || clean.endsWith(".m4a") ||
            clean.endsWith(".txt") || clean.endsWith(".epub") ||
            url.startsWith("content://") || url.startsWith("file://")
    }
}
