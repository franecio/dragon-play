package com.dragon.play

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/**
 * Busca capas reais em APIs públicas e sem chave:
 *  - filmes/séries : iTunes Search (artworkUrl100 -> 600x600)
 *  - animes        : AniList GraphQL (coverImage.large)
 *  - novels        : Open Library (cover_i)
 * Cache em memória (LruCache) + disco (cacheDir/covers).
 */
class CoverLoader(context: Context) {

    private val appContext = context.applicationContext
    private val mem = LruCache<String, Bitmap>(80)
    private val executor = Executors.newFixedThreadPool(4)
    private val main = Handler(Looper.getMainLooper())
    private val dir = File(appContext.cacheDir, "covers").apply { mkdirs() }

    fun load(item: CatalogItem, into: ImageView) {
        into.tag = item.id
        val cached = mem.get(item.id)
        if (cached != null) {
            into.setImageBitmap(cached)
            into.alpha = 1f
            return
        }
        into.setImageDrawable(null)
        into.alpha = 0f

        executor.execute {
            var bmp = readDisk(item.id)
            if (bmp == null) {
                bmp = fetch(item)
                if (bmp != null) writeDisk(item.id, bmp)
            }
            if (bmp != null) mem.put(item.id, bmp)
            finalBmp(bmp, into, item.id)
        }
    }

    private fun finalBmp(bmp: Bitmap?, into: ImageView, id: String) {
        main.post {
            if (into.tag == id && bmp != null && !bmp.isRecycled) {
                into.setImageBitmap(bmp)
                into.animate().alpha(1f).setDuration(180).start()
            }
        }
    }

    private fun fetch(item: CatalogItem): Bitmap? {
        return try {
            val art = archiveThumb(item.url)
                ?: when (item.type) {
                    "anime" -> anilist(item.title)
                    "novel" -> openLibrary(item.title)
                    "rede", "series" -> itunes(item.title, "tvShow")
                        ?: favicon(item.url)
                    else -> itunes(item.title, "movie") ?: favicon(item.url)
                }
            if (art.isNullOrBlank()) null else download(art)
        } catch (_: Exception) {
            null
        }
    }

    /** Internet Archive publica uma miniatura para cada item: /services/img/<identifier>. */
    private fun archiveThumb(url: String): String? {
        val regex = Regex("archive\\.org/download/([^/]+)/")
        val id = regex.find(url)?.groupValues?.getOrNull(1) ?: return null
        return if (id.isBlank()) null else "https://archive.org/services/img/$id"
    }

    /** Último recurso para links de serviços: favicon do domínio. */
    private fun favicon(url: String): String? {
        val host = java.net.URI(url).host ?: return null
        if (host.isBlank()) return null
        return "https://www.google.com/s2/favicons?domain=$host&sz=256"
    }

    private fun itunes(title: String, media: String): String? {
        val q = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        val url = "https://itunes.apple.com/search?term=$q&media=$media&limit=1"
        val body = http(url, "GET", null) ?: return null
        val results = JSONObject(body).optJSONArray("results") ?: return null
        val art = results.optJSONObject(0)?.optString("artworkUrl100") ?: return null
        if (art.isBlank()) return null
        return art.replace("100x100bb", "600x600bb")
    }

    private fun anilist(title: String): String? {
        val query = "query(\$s: String){Media(search:\$s, type: ANIME){coverImage{large}}}"
        val payload = JSONObject()
            .put("query", query)
            .put("variables", JSONObject().put("s", title))
            .toString()
        val body = http("https://graphql.anilist.co", "POST", payload) ?: return null
        return JSONObject(body)
            .optJSONObject("data")
            ?.optJSONObject("Media")
            ?.optJSONObject("coverImage")
            ?.optString("large")
    }

    private fun openLibrary(title: String): String? {
        val q = URLEncoder.encode(title, "UTF-8").replace("+", "%20")
        val body = http("https://openlibrary.org/search.json?title=$q&limit=1", "GET", null) ?: return null
        val docs = JSONObject(body).optJSONArray("docs") ?: return null
        val cover = docs.optJSONObject(0)?.optInt("cover_i", 0) ?: 0
        return if (cover > 0) "https://covers.openlibrary.org/b/id/$cover-L.jpg" else null
    }

    private fun http(url: String, method: String, body: String?): String? {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 12000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "DragonPlay/1.1 (Android)")
        conn.setRequestProperty("Accept", "application/json,image/*")
        if (method == "POST") {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.outputStream.use { it.write(body?.toByteArray(Charsets.UTF_8) ?: ByteArray(0)) }
        }
        try {
            if (conn.responseCode !in 200..299) return null
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun download(url: String): Bitmap? {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 12000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "DragonPlay/1.1 (Android)")
        try {
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } finally {
            conn.disconnect()
        }
    }

    private fun fileFor(id: String) = File(dir, Integer.toHexString(id.hashCode()) + ".jpg")

    private fun readDisk(id: String): Bitmap? {
        return try {
            val f = fileFor(id)
            if (!f.exists() || f.length() == 0L) null
            else BitmapFactory.decodeFile(f.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    private fun writeDisk(id: String, bmp: Bitmap) {
        try {
            fileFor(id).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        } catch (_: Exception) {
        }
    }
}

/** Baixa o catálogo remoto publicado no GitHub (catalog.json na raiz do repo). */
object RemoteCatalog {
    const val URL = "https://raw.githubusercontent.com/franecio/dragon-play/main/catalog.json"

    fun fetch(url: String = URL): String? {
        return try {
            val conn = java.net.URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 12000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "DragonPlay/1.1 (Android)")
            conn.setRequestProperty("Cache-Control", "no-cache")
            try {
                if (conn.responseCode !in 200..299) null
                else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }
}
