package com.acoplay.gustavo

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import org.json.JSONArray

// Endereço do app na hospedagem (onde fica a pasta do painel)
const val ENDERECO = "https://acoplay.com/gustavo/"

class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pendente: Pair<List<MediaItem>, Int>? = null
    private val handler = Handler(Looper.getMainLooper())

    private val atualizar = object : Runnable {
        override fun run() {
            enviarEstado()
            handler.postDelayed(this, 500)
        }
    }

    private val ouvinte = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = enviarEstado()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Ponte(), "Android")
        setContentView(web)
        web.loadUrl(ENDERECO)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else moveTaskToBack(true)
            }
        })
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val f = MediaController.Builder(this, token).buildAsync()
        controllerFuture = f
        f.addListener({
            try {
                val c = f.get()
                controller = c
                c.addListener(ouvinte)
                pendente?.let { tocarLista(it.first, it.second); pendente = null }
                enviarEstado()
            } catch (_: Exception) { }
        }, ContextCompat.getMainExecutor(this))
        handler.post(atualizar)
    }

    override fun onStop() {
        handler.removeCallbacks(atualizar)
        controller?.removeListener(ouvinte)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onStop()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    private fun enviarEstado() {
        val c = controller ?: return
        val idx = if (c.mediaItemCount > 0) c.currentMediaItemIndex else -1
        val dur = if (c.duration > 0) c.duration else 0L
        web.evaluateJavascript(
            "window.nativeState&&nativeState($idx,${c.isPlaying},${c.currentPosition},$dur)", null
        )
    }

    private fun tocarLista(itens: List<MediaItem>, indice: Int) {
        val c = controller
        if (c == null) { pendente = Pair(itens, indice); return }
        c.setMediaItems(itens, indice, 0L)
        c.repeatMode = Player.REPEAT_MODE_ALL
        c.prepare()
        c.play()
    }

    // Funções que o index.html chama (Android.playList, Android.toggle...)
    inner class Ponte {
        @JavascriptInterface
        fun playList(json: String, indice: Int) {
            val arr = JSONArray(json)
            val itens = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val meta = MediaMetadata.Builder()
                    .setTitle(o.optString("title"))
                    .setArtist(o.optString("artist"))
                    .setAlbumTitle("App do Gustavo")
                    .setArtworkUri(Uri.parse(o.optString("art")))
                    .build()
                MediaItem.Builder()
                    .setMediaId(i.toString())
                    .setUri(o.getString("url"))
                    .setMediaMetadata(meta)
                    .build()
            }
            runOnUiThread { tocarLista(itens, indice) }
        }

        @JavascriptInterface
        fun toggle() = runOnUiThread { controller?.let { if (it.isPlaying) it.pause() else it.play() } }

        @JavascriptInterface
        fun pause() = runOnUiThread { controller?.pause() }

        @JavascriptInterface
        fun next() = runOnUiThread { controller?.seekToNextMediaItem() }

        @JavascriptInterface
        fun prev() = runOnUiThread { controller?.seekToPreviousMediaItem() }
    }
}
