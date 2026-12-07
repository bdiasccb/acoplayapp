package com.acoplay.financas

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Busca as recargas pagas que ainda faltam creditar (no nosso servidor). */
private fun pendentes(base: String, chave: String): org.json.JSONArray {
    val u = URL(base.trimEnd('/') + "/pend.php?k=" + URLEncoder.encode(chave, "UTF-8") + "&acao=listar")
    val con = u.openConnection() as HttpURLConnection
    con.connectTimeout = 15000; con.readTimeout = 20000
    try { return JSONObject(con.inputStream.bufferedReader().readText()).optJSONArray("pendentes") ?: org.json.JSONArray() }
    finally { con.disconnect() }
}

/** JS que roda DENTRO do painelcliente.com (mesma origem) e credita cada pendência. */
private fun orquestrador(base: String, chave: String): String {
    val js = """
(async function(){
  var base="@BASE@"; var k="@KEY@";
  function log(m){ try{Android.log(m);}catch(e){} }
  var meta=document.querySelector('meta[name=csrf-token]');
  var token=meta?meta.content:'';
  if(!token){ log('Faca login no painel acima e toque em Creditar agora.'); return; }
  var r=await fetch(base+'/pend.php?k='+k+'&acao=listar').then(function(x){return x.json();}).catch(function(){return {};});
  var list=(r.pendentes||[]);
  if(!list.length){ log('Nenhuma recarga pendente.'); return; }
  log(list.length+' recarga(s) para creditar...');
  for(var i=0;i<list.length;i++){
    var p=list[i];
    try{
      var u='/API.php?action=get_resellers&reseller=&draw=1&start=0&length=5&search[value]='+encodeURIComponent(p.login_painel)+'&search[regex]=false&order[0][column]=2&order[0][dir]=desc&columns[0][data]=username&columns[3][data]=credits&columns[6][data]=action';
      var q=await fetch(u,{headers:{'X-Requested-With':'XMLHttpRequest'}}).then(function(x){return x.json();});
      var rows=q.data||[]; var row=null;
      for(var j=0;j<rows.length;j++){ if((rows[j].username||'')===p.login_painel){ row=rows[j]; break; } }
      if(!row && rows.length) row=rows[0];
      var rid=null;
      if(row){ var s=JSON.stringify(row); var m1=s.match(/data-id[^0-9]{0,3}(\d+)/); if(m1) rid=m1[1]; if(!rid){ var m2=s.match(/"id"[^0-9]{0,3}(\d+)/); if(m2) rid=m2[1]; } }
      if(!rid){ log('Nao achei o revendedor '+p.login_painel); continue; }
      var body=new URLSearchParams(); body.append('action','change_credits'); body.append('reseller_id',rid); body.append('credits',String(p.qtd)); body.append('desc','Recarga AcoFinancas'); body.append('token',token);
      var res=await fetch('/API.php',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded','X-Requested-With':'XMLHttpRequest'},body:body}).then(function(x){return x.json();});
      if(res && res.result==='success'){ await fetch(base+'/pend.php?k='+k+'&acao=feito&id='+p.id); Android.feito(); log('OK: '+(p.apelido||p.login_painel)+' +'+p.qtd+' creditos'); }
      else { log('Falhou creditar '+p.login_painel); }
    }catch(e){ log('Erro em '+p.login_painel); }
  }
  log('Pronto.');
})();
"""
    return js.replace("@BASE@", base.trimEnd('/')).replace("@KEY@", chave)
}

private class Ponte(val h: Handler, val logs: SnapshotStateList<String>, val aoFeito: () -> Unit) {
    @JavascriptInterface fun log(m: String) { h.post { logs.add(0, m); while (logs.size > 20) logs.removeAt(logs.size - 1) } }
    @JavascriptInterface fun feito() { h.post { aoFeito() } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Revendas() {
    val ctx = LocalContext.current
    val base = Conf.url(ctx); val chave = Conf.chave(ctx)
    val h = remember { Handler(Looper.getMainLooper()) }
    val logs = remember { mutableStateListOf<String>() }
    var qtdPend by remember { mutableStateOf(-1) }
    var atualizar by remember { mutableIntStateOf(0) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var abrirPainel by remember { mutableStateOf(false) }

    LaunchedEffect(atualizar) {
        while (true) {
            try { qtdPend = withContext(Dispatchers.IO) { pendentes(base, chave).length() } } catch (_: Exception) {}
            delay(30_000)
        }
    }

    Column(Modifier.fillMaxSize().background(Fundo).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("🔁 Revendas", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(18.dp)) {
            Text("Recargas pagas esperando crédito", color = Color(0xFF94A3B8))
            Text(if (qtdPend < 0) "..." else "$qtdPend", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
            if (qtdPend == 0) Text("Tudo em dia 🙂", color = Color(0xFF22C55E))
        }

        if (!abrirPainel) {
            Button({ abrirPainel = true }, enabled = qtdPend != 0, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(if (qtdPend > 0) "Abrir painel e creditar ($qtdPend)" else "Abrir painel")
            }
            Text("Abre o painel do PlayFast aqui dentro. Se pedir login, você entra uma vez (o captcha é você que resolve). Depois é só tocar em “Creditar agora”.", color = Color(0xFF94A3B8), fontSize = 13.sp)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ web?.evaluateJavascript(orquestrador(base, chave), null) }, modifier = Modifier.weight(1f)) { Text("Creditar agora") }
                OutlinedButton({ web?.reload() }) { Text("↻") }
                OutlinedButton({ abrirPainel = false }) { Text("Fechar") }
            }
            AndroidView(factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = WebViewClient()
                    addJavascriptInterface(Ponte(h, logs) { atualizar++ }, "Android")
                    loadUrl("https://painelcliente.com/resellers")
                    web = this
                }
            }, modifier = Modifier.fillMaxWidth().height(420.dp).clip(RoundedCornerShape(12.dp)))
        }

        if (logs.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Andamento", color = Color.White, fontWeight = FontWeight.Bold)
            for (l in logs) Text("• $l", color = Color(0xFF94A3B8), fontSize = 13.sp)
        }
    }
}
