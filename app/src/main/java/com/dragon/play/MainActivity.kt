package com.dragon.play

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var store: CatalogStore
    private lateinit var adapter: CardAdapter
    private lateinit var grid: RecyclerView
    private lateinit var empty: TextView
    private lateinit var tabs: LinearLayout
    private lateinit var search: EditText

    private data class Tab(
        val type: String?,
        val label: String,
        val favorites: Boolean = false,
        val mine: Boolean = false,
        val history: Boolean = false,
        val free: Boolean = false
    )

    private val tabList = listOf(
        Tab(null, "TUDO"),
        Tab(null, "CONTINUAR", history = true),
        Tab(null, "GRÁTIS", free = true),
        Tab("rede", "REDES"),
        Tab("movie", "FILMES"),
        Tab("series", "SÉRIES"),
        Tab("anime", "ANIMES"),
        Tab("novel", "NOVELS"),
        Tab(null, "FAVORITOS", favorites = true),
        Tab(null, "MINHA MÍDIA", mine = true)
    )
    private lateinit var coverLoader: CoverLoader
    private var selected = 0
    private var chipViews = mutableListOf<TextView>()
    private var addDialog: Dialog? = null
    private var addUrlField: EditText? = null
    private var addTitleField: EditText? = null

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { }
            addUrlField?.setText(uri.toString())
            if (addTitleField?.text.isNullOrBlank()) {
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
                if (!name.isNullOrBlank()) addTitleField?.setText(name)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = CatalogStore(this)
        coverLoader = CoverLoader(this)
        grid = findViewById(R.id.grid)
        empty = findViewById(R.id.empty)
        tabs = findViewById(R.id.tabs)
        search = findViewById(R.id.search)

        grid.layoutManager = GridLayoutManager(this, spanCount())
        grid.addItemDecoration(spacing(6))
        adapter = CardAdapter(
            emptyList(),
            { id -> store.isFavorite(id) },
            { id -> store.progressFraction(id) },
            coverLoader,
            { item -> openDetail(item) },
            { item ->
                store.toggleFavorite(item.id)
                reload()
                toast(if (store.isFavorite(item.id)) "Adicionado aos favoritos" else "Removido dos favoritos")
            }
        )
        grid.adapter = adapter

        buildTabs()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { reload() }
        })
        findViewById<Button>(R.id.addBtn).setOnClickListener { openAddDialog() }
        reload()
        syncCatalog()
    }

    /** Atualiza o catálogo público do GitHub em segundo plano; falha silenciosa. */
    private fun syncCatalog() {
        Thread {
            val text = RemoteCatalog.fetch()
            if (!text.isNullOrBlank() && store.saveRemote(text)) {
                runOnUiThread { reload() }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun buildTabs() {
        tabs.removeAllViews()
        chipViews.clear()
        tabList.forEachIndexed { index, tab ->
            val tv = TextView(this).apply {
                text = tab.label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(9), dp(14), dp(9))
                background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_chip)
                isFocusable = true
                isClickable = true
                setOnClickListener { selectTab(index) }
                onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
                    v.animate().scaleX(if (hasFocus) 1.06f else 1f)
                        .scaleY(if (hasFocus) 1.06f else 1f).setDuration(120).start()
                    updateChipColors()
                }
            }
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = dp(7)
            tabs.addView(tv, lp)
            chipViews.add(tv)
        }
        updateChipColors()
    }

    private fun selectTab(index: Int) {
        selected = index
        updateChipColors()
        reload()
    }

    private fun updateChipColors() {
        chipViews.forEachIndexed { index, tv ->
            tv.isSelected = index == selected
            tv.setTextColor(
                if (index == selected || tv.hasFocus()) Color.WHITE
                else ContextCompat.getColor(this, R.color.dragon_muted)
            )
        }
    }

    private fun reload() {
        val tab = tabList[selected]
        val list = store.query(
            tab.type,
            search.text.toString(),
            tab.favorites,
            tab.mine,
            tab.history,
            tab.free
        )
        adapter.submit(list)
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        grid.post {
            if (list.isNotEmpty() && !search.hasFocus()) {
                (grid.layoutManager as? GridLayoutManager)
                    ?.findViewByPosition(0)?.requestFocus()
            }
        }
    }

    private fun openDetail(item: CatalogItem) {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_detail)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.92).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        dialog.findViewById<TextView>(R.id.dTitle).text = item.title
        dialog.findViewById<TextView>(R.id.dKind).text =
            "${item.typeLabel()}  ·  ${item.source}"
        dialog.findViewById<TextView>(R.id.dDesc).text =
            item.desc.ifBlank { "Sem descrição." }
        val play = dialog.findViewById<Button>(R.id.dPlay)
        play.text = when {
            item.type == "novel" -> "LER"
            item.web -> "ABRIR SITE OFICIAL"
            else -> "ASSISTIR"
        }
        play.setOnClickListener {
            dialog.dismiss()
            if (item.web) openWeb(item.url)
            else if (item.type == "novel") openReader(item)
            else openPlayer(item)
        }
        val fav = dialog.findViewById<Button>(R.id.dFav)
        fav.text = if (store.isFavorite(item.id)) "★  FAVORITO" else "☆  FAVORITAR"
        fav.setOnClickListener {
            store.toggleFavorite(item.id)
            fav.text = if (store.isFavorite(item.id)) "★  FAVORITO" else "☆  FAVORITAR"
            reload()
        }
        val remove = dialog.findViewById<Button>(R.id.dRemove)
        remove.visibility = if (item.custom) View.VISIBLE else View.GONE
        remove.setOnClickListener {
            store.removeCustom(item.id)
            dialog.dismiss()
            reload()
        }
        dialog.findViewById<Button>(R.id.dClose).setOnClickListener { dialog.dismiss() }
        dialog.show()
        play.requestFocus()
    }

    private fun openPlayer(item: CatalogItem) {
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra("id", item.id)
            putExtra("title", item.title)
            putExtra("url", normalize(item.url))
        })
    }

    private fun openReader(item: CatalogItem) {
        startActivity(Intent(this, ReaderActivity::class.java).apply {
            putExtra("id", item.id)
            putExtra("title", item.title)
            putExtra("url", normalize(item.url))
        })
    }

    private fun normalize(url: String): String {
        return when {
            url.startsWith("/") -> "file://$url"
            url.startsWith("storage/") -> "file:///$url"
            else -> url
        }
    }

    private fun openWeb(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            toast("Nenhum navegador encontrado")
        }
    }

    private fun openAddDialog() {
        val dialog = Dialog(this)
        dialog.setContentView(R.layout.dialog_add)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.94).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        addDialog = dialog
        val title = dialog.findViewById<EditText>(R.id.aTitle)
        val url = dialog.findViewById<EditText>(R.id.aUrl)
        val desc = dialog.findViewById<EditText>(R.id.aDesc)
        val err = dialog.findViewById<TextView>(R.id.aError)
        addTitleField = title
        addUrlField = url

        val kindsBar = dialog.findViewById<LinearLayout>(R.id.aKinds)
        val kinds = listOf("movie" to "FILME", "series" to "SÉRIE", "anime" to "ANIME", "novel" to "NOVEL")
        var kind = "movie"
        val kindViews = mutableListOf<TextView>()

        fun refreshKinds() {
            kinds.forEachIndexed { index, pair ->
                val tv = kindViews.getOrNull(index) ?: return@forEachIndexed
                tv.isSelected = pair.first == kind
                tv.setTextColor(if (tv.isSelected) Color.WHITE else ContextCompat.getColor(this, R.color.dragon_muted))
            }
        }

        kinds.forEach { pair ->
            val tv = TextView(this).apply {
                text = pair.second
                textSize = 10.5f
                gravity = Gravity.CENTER
                setPadding(dp(11), dp(8), dp(11), dp(8))
                background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_chip)
                isFocusable = true
                isClickable = true
                setOnClickListener {
                    kind = pair.first
                    refreshKinds()
                }
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.marginEnd = dp(5)
            kindsBar.addView(tv, lp)
            kindViews.add(tv)
        }
        refreshKinds()

        dialog.findViewById<Button>(R.id.aPick).setOnClickListener {
            filePicker.launch(arrayOf("*/*"))
        }
        dialog.findViewById<Button>(R.id.aCancel).setOnClickListener { dialog.dismiss() }
        dialog.findViewById<Button>(R.id.aSave).setOnClickListener {
            val t = title.text.toString().trim()
            val u = url.text.toString().trim()
            if (t.isEmpty() || u.isEmpty()) {
                err.text = "Preencha nome e link/arquivo."
                return@setOnClickListener
            }
            var finalKind = kind
            val lower = u.lowercase()
            if (finalKind == "movie" && (lower.contains(".txt") || lower.contains(".epub"))) {
                finalKind = "novel"
            }
            store.addCustom(t, u, finalKind, desc.text.toString().trim())
            dialog.dismiss()
            selected = 0
            updateChipColors()
            reload()
            toast("Adicionado à sua mídia")
        }
        dialog.show()
        title.requestFocus()
    }

    private fun spanCount(): Int {
        val w = resources.configuration.screenWidthDp
        return when {
            w >= 1000 -> 5
            w >= 760 -> 4
            w >= 520 -> 3
            else -> 2
        }
    }

    private fun spacing(half: Int): RecyclerView.ItemDecoration {
        return object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(
                outRect: android.graphics.Rect,
                view: View,
                parent: RecyclerView,
                state: RecyclerView.State
            ) {
                val s = dp(half)
                outRect.left = s
                outRect.right = s
                outRect.top = s
                outRect.bottom = s
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
