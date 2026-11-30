package com.dragon.play

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ExtensionInfo(
    val id: String,
    val name: String,
    val desc: String,
    val version: String,
    val url: String,
    val tags: String,
    val count: Int
)

/**
 * Loja de extensões do Dragon Play: pacotes de catálogo só com filmes e séries.
 * O índice vem do GitHub (extensions.json) com fallback para o asset embutido.
 * Cada extensão instalada guarda seus itens em SharedPreferences e entra no catálogo.
 */
class ExtensionStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("dragon_ext", Context.MODE_PRIVATE)

    companion object {
        const val INDEX_URL =
            "https://raw.githubusercontent.com/franecio/dragon-play/main/extensions.json"
    }

    fun index(): List<ExtensionInfo> {
        val cached = prefs.getString("index", "") ?: ""
        val text = if (cached.isNotBlank()) cached else readAsset()
        return parseIndex(text)
    }

    /** Baixa o índice atualizado do GitHub. */
    fun refreshIndex(): Boolean {
        val text = RemoteCatalog.fetch(INDEX_URL) ?: return false
        val list = parseIndex(text)
        if (list.isEmpty()) return false
        prefs.edit().putString("index", text).apply()
        return true
    }

    private fun readAsset(): String = try {
        context.assets.open("extensions.json").bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        "[]"
    }

    private fun parseIndex(text: String): List<ExtensionInfo> {
        return try {
            val arr = JSONArray(text)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ExtensionInfo(
                    id = o.optString("id"),
                    name = o.optString("name", "Extensão"),
                    desc = o.optString("desc", ""),
                    version = o.optString("version", "1.0"),
                    url = o.optString("url", ""),
                    tags = o.optString("tags", "filmes · séries"),
                    count = o.optInt("count", 0)
                )
            }.filter { it.id.isNotBlank() && it.url.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun installedIds(): Set<String> {
        val raw = prefs.getString("installed", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun isInstalled(id: String): Boolean = installedIds().contains(id)

    private fun saveInstalled(ids: Set<String>) {
        prefs.edit().putString("installed", JSONArray(ids.toList()).toString()).apply()
    }

    fun installedCount(): Int = installedIds().size

    /** Baixa o pacote, valida filmes/séries e guarda. */
    fun install(info: ExtensionInfo): Int {
        val text = RemoteCatalog.fetch(info.url) ?: return -1
        val items = CatalogJson.parseArray(text).filter { it.type in TYPES }
        if (items.isEmpty()) return -1
        prefs.edit()
            .putString("items_" + info.id, text)
            .apply()
        saveInstalled(installedIds() + info.id)
        return items.size
    }

    fun remove(id: String) {
        prefs.edit().remove("items_" + id).apply()
        saveInstalled(installedIds() - id)
    }

    fun items(id: String): List<CatalogItem> {
        val raw = prefs.getString("items_" + id, "[]") ?: "[]"
        return CatalogJson.parseArray(raw).filter { it.type in TYPES }
    }

    fun allItems(): List<CatalogItem> = installedIds().flatMap { items(it) }

    fun itemCount(id: String): Int = items(id).size

    private val TYPES = setOf("movie", "series", "anime")
}
