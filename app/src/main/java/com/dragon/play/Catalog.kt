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
    val custom: Boolean = false,
    val free: Boolean = false
) {
    fun typeLabel(): String = when (type) {
        "movie" -> "FILME"
        "series" -> "SÉRIE"
        "anime" -> "ANIME"
        "novel" -> "NOVEL"
        "rede" -> "REDE"
        else -> "MÍDIA"
    }
}

class CatalogStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("dragon_play", Context.MODE_PRIVATE)
    private val bundled: List<CatalogItem> by lazy { loadBundled() }
    private val favorites: MutableSet<String> by lazy { loadFavorites().toMutableSet() }

    private fun loadBundled(): List<CatalogItem> {
        val catalog = readAsset("catalog.json")
        val networks = readAsset("networks.json")
        val free = readAsset("free_catalog.json")
        return parseArray(catalog, false) + parseArray(networks, false) + parseArray(free, false)
    }

    private fun readAsset(name: String): String {
        return try {
            context.assets.open(name).bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            "[]"
        }
    }

    private fun parseArray(text: String, custom: Boolean): List<CatalogItem> {
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).map { parse(arr.getJSONObject(it), custom) }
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
            custom = custom,
            free = o.optBoolean("free", false)
        )
    }

    private fun customItems(): List<CatalogItem> =
        parseArray(prefs.getString("custom_items", "[]") ?: "[]", true)

    private fun remoteItems(): List<CatalogItem> =
        parseArray(prefs.getString("remote_items", "[]") ?: "[]", false)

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

    /** Guarda o catálogo remoto (JSON baixado do GitHub) e mescla na biblioteca. */
    fun saveRemote(text: String): Boolean {
        val items = parseArray(text, false)
        if (items.isEmpty()) return false
        prefs.edit().putString("remote_items", text).apply()
        return true
    }

    fun remoteCount(): Int = remoteItems().size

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

    private val visibleTypes = setOf("movie", "series")

    fun all(): List<CatalogItem> = (customItems() + remoteItems() + bundled)
        .distinctBy { it.id }
        .filter { it.type in visibleTypes }

    fun query(
        type: String?,
        text: String,
        favoritesOnly: Boolean,
        mineOnly: Boolean,
        historyOnly: Boolean = false,
        freeOnly: Boolean = false
    ): List<CatalogItem> {
        val term = text.trim().lowercase()
        val base = if (historyOnly) continueWatching(200) else all()
        return base.filter { item ->
            val okType = type == null || item.type == type
            val okFav = !favoritesOnly || favorites.contains(item.id)
            val okMine = !mineOnly || item.custom
            val okFree = !freeOnly || item.free
            val okText = term.isEmpty() || item.title.lowercase().contains(term) ||
                item.desc.lowercase().contains(term) || item.source.lowercase().contains(term)
            okType && okFav && okMine && okFree && okText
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

    fun saveProgress(id: String, position: Long, duration: Long = 0L) {
        if (id.isEmpty()) return
        val editor = prefs.edit()

        val p = readJson("progress")
        p.put(id, position)
        editor.putString("progress", p.toString())

        if (duration > 0) {
            val d = readJson("durations")
            d.put(id, duration)
            editor.putString("durations", d.toString())
        }

        val t = readJson("last_played")
        t.put(id, System.currentTimeMillis())
        editor.putString("last_played", t.toString())

        editor.apply()
    }

    fun progress(id: String): Long = readJson("progress").optLong(id, 0L)

    fun duration(id: String): Long = readJson("durations").optLong(id, 0L)

    fun lastPlayed(id: String): Long = readJson("last_played").optLong(id, 0L)

    /** Posição de leitura (scroll Y) fica separada do progresso de vídeo. */
    fun saveScroll(id: String, y: Int) {
        if (id.isEmpty()) return
        val s = readJson("scroll")
        s.put(id, y)
        prefs.edit().putString("scroll", s.toString()).apply()
    }

    fun scrollY(id: String): Int = readJson("scroll").optInt(id, 0)

    /** Fração assistida de 0 a 1, ou 0 se não houver progresso útil. */
    fun progressFraction(id: String): Float {
        val pos = progress(id)
        val dur = duration(id)
        if (pos <= 0) return 0f
        if (dur <= 0) return 0f
        return (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    }

    fun continueWatching(limit: Int = 20): List<CatalogItem> {
        return all()
            .filter { item ->
                val pos = progress(item.id)
                val dur = duration(item.id)
                pos > 5000 && (dur <= 0 || pos < dur * 0.97)
            }
            .sortedByDescending { lastPlayed(it.id) }
            .take(limit)
    }

    private fun readJson(key: String): JSONObject {
        return try {
            JSONObject(prefs.getString(key, "{}") ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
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
