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
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {

    private lateinit var store: CatalogStore
    private lateinit var coverLoader: CoverLoader
    private lateinit var adapter: CardAdapter
    private lateinit var grid: RecyclerView
    private lateinit var empty: TextView
    private lateinit var search: EditText
    private lateinit var sectionTitle: TextView
    private lateinit var countLabel: TextView
    private lateinit var navColumn: LinearLayout
    private lateinit var navStripRow: LinearLayout
    private lateinit var navStrip: View
    private lateinit var sidebar: View
    private lateinit var continueRow: LinearLayout
    private lateinit var relatedRow: LinearLayout
    private lateinit var continueScroll: View
    private lateinit var relatedScroll: View
    private lateinit var continueLabel: TextView
    private lateinit var relatedLabel: TextView
    private lateinit var addBtn: Button

    private data class Nav(
        val type: String?,
        val label: String,
        val favorites: Boolean = false,
        val mine: Boolean = false,
        val history: Boolean = false,
        val free: Boolean = false,
        val group: String = "CATÁLOGO"
    )

    private val navList = listOf(
        Nav(null, "INÍCIO"),
        Nav(null, "CONTINUAR", history = true),
        Nav(null, "GRÁTIS", free = true),
        Nav("rede", "REDES"),
        Nav("movie", "FILMES"),
        Nav("series", "SÉRIES"),
        Nav("anime", "ANIMES"),
        Nav("novel", "NOVELS"),
        Nav(null, "FAVORITOS", favorites = true, group = "BIBLIOTECA"),
        Nav(null, "MINHA MÍDIA", mine = true, group = "BIBLIOTECA")
    )

    private var selected = 0
    private val navViewsSide = mutableListOf<TextView>()
    private val navViewsStrip = mutableListOf<TextView>()
    private var compact = false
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
        search = findViewById(R.id.search)
        sectionTitle = findViewById(R.id.sectionTitle)
        countLabel = findViewById(R.id.countLabel)
        navColumn = findViewById(R.id.nav)
        navStripRow = findViewById(R.id.navStripRow)
        navStrip = findViewById(R.id.navStrip)
        sidebar = findViewById(R.id.sidebar)
        continueRow = findViewById(R.id.continueRow)
        relatedRow = findViewById(R.id.relatedRow)
        continueScroll = findViewById(R.id.continueScroll)
        relatedScroll = findViewById(R.id.relatedScroll)
        continueLabel = findViewById(R.id.continueLabel)
        relatedLabel = findViewById(R.id.relatedLabel)
        addBtn = findViewById(R.id.addBtn)

        setupResponsive()
        grid.layoutManager = GridLayoutManager(this, spanCount())
        grid.addItemDecoration(spacing(6))
        adapter = CardAdapter(
            emptyList(),
            { id -> store.isFavorite(id) },
            { id -> store.progressFraction(id) },
            coverLoader,
            { item -> openDetail(item) },
            { item -> toggleFavorite(item) }
        )
        grid.adapter = adapter

        buildNav()
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { reload() }
        })
        addBtn.setOnClickListener { openAddDialog() }
        reload()
        syncCatalog()

        if (!compact) {
            navViewsSide.firstOrNull()?.post { navViewsSide.firstOrNull()?.requestFocus() }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) reload()
    }

    /**
     * Em telas estreitas (celular) a barra lateral vira uma faixa horizontal no topo.
     * Em TV box / tablet a barra fica fixa na esquerda.
     */
    private fun setupResponsive() {
        val cfg = resources.configuration
        compact = cfg.screenWidthDp < 700
        if (compact) {
            sidebar.visibility = View.GONE
            navStrip.visibility = View.VISIBLE
            addBtn.text = "+"
            addBtn.setPaddingRelative(dp(12), 0, dp(12), 0)
            sectionTitle.textSize = 16f
            findViewById<View>(R.id.content)?.setPadding(
                dp(12), dp(10), dp(12), dp(8)
            )
            val h = cfg.screenHeightDp
            val rowH = if (h < 560) dp(138) else dp(158)
            continueScroll.layoutParams = continueScroll.layoutParams.apply { height = rowH }
            relatedScroll.layoutParams = relatedScroll.layoutParams.apply { height = rowH }
            if (h < 520) {
                relatedLabel.visibility = View.GONE
                relatedScroll.visibility = View.GONE
            }
        } else {
            sidebar.layoutParams = sidebar.layoutParams.apply { width = dp(212) }
        }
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

    // ---------------------------------------------------------------- navegação

    private fun buildNav() {
        navColumn.removeAllViews()
        navStripRow.removeAllViews()
        navViewsSide.clear()
        navViewsStrip.clear()

        var lastGroup: String? = null
        navList.forEachIndexed { index, nav ->
            if (!compact && nav.group != lastGroup) {
                lastGroup = nav.group
                navColumn.addView(groupLabel(nav.group))
            }
            val side = navView(nav.label, wide = true).apply {
                setOnClickListener { selectTab(index) }
            }
            navColumn.addView(side, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(4) })
            navViewsSide.add(side)

            val strip = navView(nav.label, wide = false).apply {
                setOnClickListener { selectTab(index) }
            }
            navStripRow.addView(strip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) })
            navViewsStrip.add(strip)
        }
        updateNav()
    }

    private fun groupLabel(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 9f
            letterSpacing = 0.18f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.dragon_dim))
            setPadding(dp(10), dp(12), dp(8), dp(4))
        }
    }

    private fun navView(label: String, wide: Boolean): TextView {
        return TextView(this).apply {
            text = label
            textSize = if (wide) 11f else 10f
            letterSpacing = if (wide) 0.1f else 0.06f
            gravity = if (wide) Gravity.CENTER_VERTICAL else Gravity.CENTER
            setPadding(
                if (wide) dp(11) else dp(13), if (wide) dp(10) else dp(8),
                if (wide) dp(11) else dp(13), if (wide) dp(10) else dp(8)
            )
            background = ContextCompat.getDrawable(
                this@MainActivity,
                if (wide) R.drawable.bg_nav else R.drawable.bg_chip
            )
            isFocusable = true
            isClickable = true
            onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
                v.animate().scaleX(if (hasFocus) 1.03f else 1f)
                    .scaleY(if (hasFocus) 1.03f else 1f).setDuration(110).start()
                updateNav()
            }
        }
    }

    private fun selectTab(index: Int) {
        if (index == selected && !compact) {
            updateNav()
            reload(focusContent = true)
            return
        }
        selected = index
        updateNav()
        reload(focusContent = true)
    }

    private fun updateNav() {
        val accent = ContextCompat.getColor(this, R.color.dragon_red)
        val text = ContextCompat.getColor(this, R.color.dragon_text)
        val muted = ContextCompat.getColor(this, R.color.dragon_muted)
        navViewsSide.forEachIndexed { i, v ->
            v.isSelected = i == selected
            v.setTextColor(when {
                i == selected -> accent
                v.hasFocus() -> text
                else -> muted
            })
        }
        navViewsStrip.forEachIndexed { i, v ->
            v.isSelected = i == selected
            v.setTextColor(if (i == selected || v.hasFocus()) Color.WHITE else muted)
        }
        sectionTitle.text = navList[selected].label
    }

    // ---------------------------------------------------------------- conteúdo

    private fun reload(focusContent: Boolean = false) {
        val nav = navList[selected]
        val list = store.query(
            nav.type,
            search.text.toString(),
            nav.favorites,
            nav.mine,
            nav.history,
            nav.free
        )
        adapter.submit(list)
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        countLabel.text = if (list.isEmpty()) "" else "${list.size} títulos"

        fillContinueRow()
        fillRelatedRow(nav, list)

        if (focusContent) {
            grid.scrollToPosition(0)
            grid.post {
                if (continueRow.childCount > 0) {
                    continueRow.getChildAt(0).requestFocus()
                } else if (list.isNotEmpty()) {
                    (grid.layoutManager as? GridLayoutManager)
                        ?.findViewByPosition(0)?.requestFocus()
                }
            }
        }
    }

    private fun fillContinueRow() {
        val items = store.continueWatching(14)
        continueRow.removeAllViews()
        val visible = items.isNotEmpty()
        continueLabel.visibility = if (visible) View.VISIBLE else View.GONE
        continueScroll.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) return
        val lp = miniParams()
        items.forEach { item ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_mini, continueRow, false)
            bindMini(view, item)
            continueRow.addView(view, lp())
        }
    }

    /**
     * "Mais associados": mesmo tipo da seção atual (ou do último título aberto),
     * favoritos e itens grátis primeiro, sem repetir o que já está em continuar.
     */
    private fun fillRelatedRow(nav: Nav, list: List<CatalogItem>) {
        val inContinue = store.continueWatching(14).map { it.id }.toSet()
        val anchor = nav.type
            ?: store.continueWatching(1).firstOrNull()?.type
            ?: list.firstOrNull()?.type
            ?: "movie"

        val pool = store.all().filter { it.id !in inContinue }
        val same = pool.filter { it.type == anchor }
        val rest = pool.filter { it.type != anchor }
        val ordered = (same + rest)
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<CatalogItem> { store.isFavorite(it.id) }
                    .thenByDescending { it.free }
                    .thenBy { it.title.lowercase() }
            )
            .take(16)

        relatedRow.removeAllViews()
        val visible = ordered.isNotEmpty()
        val heightSmall = resources.configuration.screenHeightDp < 520 && compact
        relatedLabel.visibility = if (visible && !heightSmall) View.VISIBLE else View.GONE
        relatedScroll.visibility = if (visible && !heightSmall) View.VISIBLE else View.GONE
        if (!visible || heightSmall) return
        val lp = miniParams()
        ordered.forEach { item ->
            val view = LayoutInflater.from(this).inflate(R.layout.item_mini, relatedRow, false)
            bindMini(view, item)
            relatedRow.addView(view, lp())
        }
    }

    private fun miniParams(): () -> LinearLayout.LayoutParams {
        return {
            LinearLayout.LayoutParams(dp(132), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(10)
            }
        }
    }

    private fun bindMini(view: View, item: CatalogItem) {
        val initials = view.findViewById<TextView>(R.id.miniInitials)
        val cover = view.findViewById<ImageView>(R.id.miniCover)
        val kind = view.findViewById<TextView>(R.id.miniKind)
        val star = view.findViewById<TextView>(R.id.miniStar)
        val title = view.findViewById<TextView>(R.id.miniTitle)
        val sub = view.findViewById<TextView>(R.id.miniSub)
        val progress = view.findViewById<ProgressBar>(R.id.miniProgress)

        initials.text = initialsOf(item.title)
        kind.text = item.typeLabel()
        title.text = item.title
        sub.text = item.source
        star.text = if (store.isFavorite(item.id)) "★" else "☆"
        star.setTextColor(
            if (store.isFavorite(item.id)) 0xFFE50914.toInt() else 0xFFFFFFFF.toInt()
        )

        val fraction = store.progressFraction(item.id)
        if (fraction > 0.01f && fraction < 0.98f) {
            progress.visibility = View.VISIBLE
            progress.progress = (fraction * 1000).toInt()
        } else {
            progress.visibility = View.GONE
        }

        cover.setImageDrawable(null)
        cover.tag = item.id
        coverLoader.load(item, cover)

        view.setOnClickListener { openDetail(item) }
        view.setOnLongClickListener {
            toggleFavorite(item)
            true
        }
        view.onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.06f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).start()
            v.elevation = if (hasFocus) 16f else 0f
        }
    }

    private fun toggleFavorite(item: CatalogItem) {
        store.toggleFavorite(item.id)
        reload()
        toast(if (store.isFavorite(item.id)) "Adicionado aos favoritos" else "Removido dos favoritos")
    }

    // ---------------------------------------------------------------- diálogos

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
            selected = navList.indexOfFirst { it.mine }
            updateNav()
            reload(focusContent = true)
            toast("Adicionado à sua mídia")
        }
        dialog.show()
        title.requestFocus()
    }

    // ---------------------------------------------------------------- utilidades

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

    private fun initialsOf(title: String): String {
        val words = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val letters = words.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }
        return if (letters.isEmpty()) "DP" else letters.joinToString("")
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
