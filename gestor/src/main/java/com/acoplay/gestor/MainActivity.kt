package com.acoplay.gestor

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * AcoPlay Gestor: abre o painel web dentro de um app.
 * O conteúdo vem sempre do servidor, então qualquer mudança no painel aparece na hora,
 * sem precisar gerar o app de novo.
 */
class MainActivity : Activity() {

    companion object {
        // Endereço do painel. Para o painel de verdade, troque newacoplay por newibo.
        const val PAINEL = "https://acoplay.com/newacoplay/"
        private const val ESCOLHER_ARQUIVO = 77
    }

    private lateinit var web: WebView
    private var arquivoCb: ValueCallback<Array<Uri>>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.setBackgroundColor(0xFF04070A.toInt())
        setContentView(web)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            mediaPlaybackRequiresUserGesture = false
            userAgentString = "$userAgentString AcoPlayGestor"
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host ?: ""
                val ehPainel = request.url.scheme?.startsWith("http") == true && host.contains("acoplay")
                if (ehPainel) return false
                // WhatsApp, links externos etc. abrem fora do app
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, request.url)) }
                return true
            }

            override fun onPageFinished(view: WebView, url: String) {
                CookieManager.getInstance().flush()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    view.loadDataWithBaseURL(PAINEL, SEM_INTERNET, "text/html", "utf-8", null)
                }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            // Permite enviar imagens (logo, fundo, banners) pelo painel
            override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                arquivoCb?.onReceiveValue(null)
                arquivoCb = cb
                return try {
                    startActivityForResult(params.createIntent(), ESCOLHER_ARQUIVO)
                    true
                } catch (e: Exception) {
                    arquivoCb = null
                    false
                }
            }
        }

        if (savedInstanceState != null) web.restoreState(savedInstanceState) else web.loadUrl(PAINEL)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == ESCOLHER_ARQUIVO) {
            arquivoCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            arquivoCb = null
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }
}

private val SEM_INTERNET = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>body{margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#04070a;color:#fff;font-family:sans-serif;text-align:center}
a{display:inline-block;margin-top:18px;padding:14px 28px;border-radius:99px;background:#3be6dc;color:#04070a;font-weight:bold;text-decoration:none}</style></head>
<body><div><h2>Sem conexão</h2><p>Verifique a internet e tente de novo.</p><a href="${MainActivity.PAINEL}">Tentar de novo</a></div></body></html>
""".trimIndent()
