package com.dragon.play

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class ReaderActivity : AppCompatActivity() {

    private lateinit var store: CatalogStore
    private lateinit var scroll: ScrollView
    private lateinit var textView: TextView
    private var mediaId = ""
    private var fontSize = 17f
    private var savedScroll = 0
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reader)
        store = CatalogStore(this)
        mediaId = intent.getStringExtra("id") ?: ""
        val title = intent.getStringExtra("title") ?: "Leitura"
        val url = intent.getStringExtra("url") ?: ""
        findViewById<TextView>(R.id.readerTitle).text = title
        scroll = findViewById(R.id.scroll)
        textView = findViewById(R.id.readerText)
        textView.textSize = fontSize
        textView.text = "Carregando texto…"

        findViewById<Button>(R.id.backBtn).setOnClickListener { finish() }
        findViewById<Button>(R.id.fontUp).setOnClickListener {
            fontSize = (fontSize + 1f).coerceAtMost(28f)
            textView.textSize = fontSize
        }
        findViewById<Button>(R.id.fontDown).setOnClickListener {
            fontSize = (fontSize - 1f).coerceAtLeast(12f)
            textView.textSize = fontSize
        }

        savedScroll = store.progress(mediaId).toInt()
        load(url)
    }

    private fun load(url: String) {
        executor.execute {
            val result = try {
                stripGutenberg(readText(url))
            } catch (exc: Exception) {
                "Falha ao carregar o texto:\n\n${exc.message}"
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                textView.text = result
                if (savedScroll > 0) {
                    scroll.post { scroll.scrollTo(0, savedScroll) }
                }
                if (result.startsWith("Falha")) {
                    Toast.makeText(this, "Verifique o link do texto", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun readText(source: String): String {
        if (source.startsWith("content://") || source.startsWith("file://")) {
            val uri = android.net.Uri.parse(source)
            contentResolver.openInputStream(uri)?.use { input ->
                return BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            } ?: throw IllegalStateException("arquivo não acessível")
        }
        val conn = URL(source).openConnection() as HttpURLConnection
        conn.connectTimeout = 20000
        conn.readTimeout = 40000
        conn.setRequestProperty("User-Agent", "DragonPlay/1.0")
        conn.instanceFollowRedirects = true
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } finally {
            conn.disconnect()
        }
    }

    private fun stripGutenberg(text: String): String {
        var body = text
        val startToken = "*** START OF THE PROJECT GUTENBERG EBOOK"
        val endToken = "*** END OF THE PROJECT GUTENBERG EBOOK"
        val start = body.indexOf(startToken)
        if (start >= 0) {
            val after = body.indexOf('\n', start)
            if (after >= 0) body = body.substring(after + 1)
        }
        val end = body.indexOf(endToken)
        if (end >= 0) body = body.substring(0, end)
        return body.trim()
    }

    override fun onPause() {
        store.saveProgress(mediaId, scroll.scrollY.toLong())
        super.onPause()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
