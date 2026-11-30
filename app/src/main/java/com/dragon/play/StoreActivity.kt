package com.dragon.play

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class StoreActivity : AppCompatActivity() {

    private lateinit var ext: ExtensionStore
    private lateinit var adapter: ExtAdapter
    private lateinit var list: RecyclerView
    private lateinit var status: TextView
    private lateinit var empty: TextView
    private val busy = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_store)
        ext = ExtensionStore(this)
        list = findViewById(R.id.extList)
        status = findViewById(R.id.extStatus)
        empty = findViewById(R.id.extEmpty)

        list.layoutManager = LinearLayoutManager(this)
        adapter = ExtAdapter(
            emptyList(),
            { id -> ext.isInstalled(id) },
            { id -> ext.itemCount(id) },
            { id -> busy.contains(id) },
            { info -> toggle(info) }
        )
        list.adapter = adapter

        findViewById<Button>(R.id.extBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.extRefresh).setOnClickListener { refresh() }
        loadIndex()
    }

    private fun loadIndex() {
        val list = ext.index()
        adapter.submit(list)
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        updateStatus()
    }

    private fun updateStatus() {
        val total = adapter.itemCount
        val on = ext.installedIds().size
        status.text = "$total extensões · $on instaladas · catálogo só com filmes e séries"
    }

    private fun refresh() {
        status.text = "Atualizando índice…"
        Thread {
            val ok = ext.refreshIndex()
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                if (!ok) {
                    status.text = "Sem conexão. Mostrando o índice embutido."
                } else {
                    loadIndex()
                    toast("Índice atualizado")
                }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun toggle(info: ExtensionInfo) {
        if (busy.contains(info.id)) return
        if (ext.isInstalled(info.id)) {
            ext.remove(info.id)
            adapter.notifyDataSetChanged()
            updateStatus()
            toast(info.name + " removida")
            return
        }

        busy.add(info.id)
        adapter.notifyDataSetChanged()
        status.text = "Instalando " + info.name + "…"

        Thread {
            val count = ext.install(info)
            runOnUiThread {
                busy.remove(info.id)
                adapter.notifyDataSetChanged()
                updateStatus()
                status.text = if (count > 0) {
                    info.name + " instalada · " + count + " títulos adicionados"
                } else {
                    "Falha ao instalar " + info.name + ". Verifique a conexão."
                }
                toast(if (count > 0) "Extensão instalada" else "Falha ao instalar")
            }
        }.apply { isDaemon = true }.start()
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
