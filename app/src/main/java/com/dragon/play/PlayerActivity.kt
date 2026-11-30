package com.dragon.play

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var store: CatalogStore
    private var mediaId = ""
    private val saver = Handler(Looper.getMainLooper())
    private val saveTask = object : Runnable {
        override fun run() {
            savePosition()
            saver.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        store = CatalogStore(this)
        mediaId = intent.getStringExtra("id") ?: ""
        val title = intent.getStringExtra("title") ?: "Dragon Play"
        val url = intent.getStringExtra("url") ?: ""

        playerView = findViewById(R.id.player)
        findViewById<TextView>(R.id.titleOverlay).text = title

        val exo = ExoPlayer.Builder(this).build()
        player = exo
        playerView.player = exo
        playerView.setKeepScreenOn(true)
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(
                    this@PlayerActivity,
                    "Não foi possível abrir: ${error.errorCodeName}",
                    Toast.LENGTH_LONG
                ).show()
            }
        })

        val startAt = store.progress(mediaId)
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.prepare()
        exo.playWhenReady = true
        if (startAt > 3000) exo.seekTo(startAt)

        hideSystemUi()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onStart() {
        super.onStart()
        saver.postDelayed(saveTask, 2000)
    }

    override fun onStop() {
        savePosition()
        saver.removeCallbacks(saveTask)
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        playerView.player = null
        super.onDestroy()
    }

    private fun savePosition() {
        val active = player ?: return
        val pos = active.currentPosition
        val dur = active.duration
        if (mediaId.isNotEmpty() && pos > 0) {
            store.saveProgress(mediaId, pos, if (dur > 0) dur else 0L)
        }
    }

    private fun hideSystemUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }
}
