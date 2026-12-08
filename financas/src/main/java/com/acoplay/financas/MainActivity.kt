package com.acoplay.financas

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

val Fundo = Color(0xFF0B1020)
val Card = Color(0xFF131C36)
val Verde = Color(0xFF22C55E)
val Muted = Color(0xFF94A3B8)
private fun real(v: Double): String = NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(v)
private fun data(s: String): String = s.split("-").let { if (it.size == 3) "${it[2]}/${it[1]}" else s }

/** Trava de abertura por digital ou PIN. */
object Trava {
    private fun p(c: Context) = c.getSharedPreferences("fin", Context.MODE_PRIVATE)
    fun ligada(c: Context) = p(c).getBoolean("trava", true)
    fun set(c: Context, v: Boolean) = p(c).edit().putBoolean("trava", v).apply()
    fun disponivel(c: Context): Boolean {
        val r = BiometricManager.from(c).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        return r == BiometricManager.BIOMETRIC_SUCCESS
    }
}

private fun pedirBiometria(act: FragmentActivity, ok: () -> Unit) {
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("AcoFinanças")
        .setSubtitle("Desbloqueie para ver suas finanças")
        .setDeviceCredentialAllowed(true)
        .build()
    val prompt = BiometricPrompt(act, ContextCompat.getMainExecutor(act),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { ok() }
        })
    try { prompt.authenticate(info) } catch (_: Exception) { ok() }
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Monitor.canais(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        Monitor.iniciar(this)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Verde)) { Raiz() } }
    }
}

@Composable
private fun Raiz() {
    val ctx = LocalContext.current
    val act = ctx as FragmentActivity
    val precisa = Trava.ligada(ctx) && Trava.disponivel(ctx)
    var destravado by remember { mutableStateOf(!precisa) }
    LaunchedEffect(Unit) { if (!destravado) pedirBiometria(act) { destravado = true } }
    if (destravado) App() else Bloqueio { pedirBiometria(act) { destravado = true } }
}

@Composable
private fun Bloqueio(tentar: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Fundo), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("🔒", fontSize = 52.sp)
            Text("AcoFinanças bloqueado", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Button(tentar, modifier = Modifier.height(50.dp)) { Text("Desbloquear") }
        }
    }
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    var pronto by remember { mutableStateOf(Conf.pronto(ctx)) }
    if (!pronto) { Box(Modifier.fillMaxSize().background(Fundo)) { Configurar { pronto = true; Monitor.iniciar(ctx) } }; return }
    var aba by remember { mutableIntStateOf(0) }
    val cores = NavigationBarItemDefaults.colors(selectedIconColor = Verde, selectedTextColor = Verde, indicatorColor = Fundo, unselectedIconColor = Muted, unselectedTextColor = Muted)
    Scaffold(containerColor = Fundo, bottomBar = {
        NavigationBar(containerColor = Card) {
            NavigationBarItem(selected = aba == 0, onClick = { aba = 0 }, icon = { Text("💰") }, label = { Text("Painel") }, colors = cores)
            NavigationBarItem(selected = aba == 1, onClick = { aba = 1 }, icon = { Text("🔁") }, label = { Text("Revendas") }, colors = cores)
        }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(Fundo)) {
            if (aba == 0) Painel { pronto = false } else Revendas()
        }
    }
}

@Composable
private fun Configurar(ok: () -> Unit) {
    val ctx = LocalContext.current
    var url by remember { mutableStateOf(Conf.url(ctx)) }
    var chave by remember { mutableStateOf(Conf.chave(ctx)) }
    var trava by remember { mutableStateOf(Trava.ligada(ctx)) }
    var msg by remember { mutableStateOf("") }
    var testando by remember { mutableStateOf(false) }
    LaunchedEffect(testando) {
        if (!testando) return@LaunchedEffect
        Conf.salvar(ctx, url, chave)
        msg = try { withContext(Dispatchers.IO) { Rede.get(ctx) }; ok(); "" } catch (e: Exception) { "Não conectou. Confira o endereço e a chave." }
        testando = false
    }
    Column(Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(30.dp))
        Text("💰 AcoFinanças", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Text("Cole os dados que aparecem na página de configuração do seu cPanel.", color = Muted)
        OutlinedTextField(url, { url = it }, label = { Text("Endereço (ex.: https://acoplay.com/financas)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(chave, { chave = it }, label = { Text("Chave") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pedir digital ou PIN ao abrir", color = Color.White)
                Text("Usa a digital; se não tiver, o PIN do celular", color = Muted, fontSize = 12.sp)
            }
            Switch(trava, { trava = it; Trava.set(ctx, it) })
        }
        if (msg.isNotBlank()) Text(msg, color = Color(0xFFF87171))
        Button({ testando = true }, enabled = !testando, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(if (testando) "Conectando..." else "Conectar") }
    }
}

private data class Lista(val titulo: String, val itens: JSONArray, val pagos: Boolean = false)

@Composable
private fun Painel(sair: () -> Unit) {
    val ctx = LocalContext.current
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var erro by remember { mutableStateOf(false) }
    var atualizar by remember { mutableIntStateOf(0) }
    var aberta by remember { mutableStateOf<Lista?>(null) }
    LaunchedEffect(atualizar) {
        while (true) {
            try { d = withContext(Dispatchers.IO) { Rede.get(ctx) }; erro = false } catch (_: Exception) { erro = true }
            delay(60_000)
        }
    }
    val j = d
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("💰 AcoFinanças", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (j != null) "Mês ${j.optString("mes")} · ${j.optInt("clientes_mensais")} clientes mensais" else if (erro) "Sem conexão" else "Carregando...", color = Muted, fontSize = 13.sp)
            }
            TextButton({ atualizar++ }) { Text("↻") }
        }
        if (j == null) { Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF15803D), Color(0xFF0E7490)))).padding(20.dp)) {
            Text("A receber no mês", color = Color.White.copy(0.85f))
            Text(real(j.optDouble("a_receber_mes")), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            val tot = j.optDouble("a_receber_mes").coerceAtLeast(1.0)
            LinearProgressIndicator(progress = { (j.optDouble("recebido_mes") / tot).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)), color = Color.White, trackColor = Color.White.copy(0.25f))
            Spacer(Modifier.height(8.dp))
            Row { Text("Recebido ${real(j.optDouble("recebido_mes"))}", color = Color.White, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text("Falta ${real(j.optDouble("falta_receber"))}", color = Color.White) }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFF2563EB)))).padding(20.dp)) {
            Text("Lucro total do mês", color = Color.White.copy(0.85f))
            Text(real(j.optDouble("lucro_total")), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Text("Clientes ${real(j.optDouble("lucro_clientes"))}   ·   Revendas ${real(j.optDouble("revendas_lucro"))}", color = Color.White, fontSize = 13.sp)
            Text("Gasto em créditos: ${real(j.optDouble("gasto_clientes") + j.optDouble("revendas_gasto"))}", color = Color.White.copy(0.85f), fontSize = 12.sp)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cartao("Vencem hoje", j.optJSONArray("vencem_hoje"), Color(0xFFF59E0B), Modifier.weight(1f)) { aberta = Lista("Vencem hoje", it) }
            Cartao("Próximos 3 dias", j.optJSONArray("proximos_3_dias"), Color(0xFF38BDF8), Modifier.weight(1f)) { aberta = Lista("Próximos 3 dias", it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cartao("Renovaram", j.optJSONArray("renovaram"), Verde, Modifier.weight(1f)) { aberta = Lista("Já renovaram este mês", it) }
            Cartao("Vencidos", j.optJSONArray("vencidos"), Color(0xFFEF4444), Modifier.weight(1f)) { aberta = Lista("Vencidos (não pagaram)", it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Cartao("Faltam no mês", j.optJSONArray("pendentes_mes"), Color(0xFFA78BFA), Modifier.weight(1f)) { aberta = Lista("Ainda vão vencer este mês", it) }
            Cartao("Pagamentos", j.optJSONArray("pagamentos_mes"), Color(0xFF34D399), Modifier.weight(1f)) { aberta = Lista("Pagamentos do mês", it, true) }
        }
        val dicas = j.optJSONArray("dicas") ?: JSONArray()
        if (dicas.length() > 0) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🧠 Resumo", color = Color.White, fontWeight = FontWeight.Bold)
            for (i in 0 until dicas.length()) Text("• " + dicas.getString(i), color = Muted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ Thread { Som.dinheiro() }.start(); var t: TextToSpeech? = null
                t = TextToSpeech(ctx) { if (it == TextToSpeech.SUCCESS) { t?.language = Locale("pt", "BR"); t?.speak("Silvana da PlayFast acabou de pagar 40 reais", TextToSpeech.QUEUE_ADD, null, "teste") } } }, modifier = Modifier.weight(1f)) { Text("🔊 Testar aviso") }
            OutlinedButton(sair, modifier = Modifier.weight(1f)) { Text("⚙ Conexão") }
        }
        Text("Atualizado: ${j.optString("atualizado")}", color = Muted, fontSize = 12.sp)
    }

    aberta?.let { l ->
        AlertDialog(onDismissRequest = { aberta = null }, confirmButton = { TextButton({ aberta = null }) { Text("Fechar") } },
            title = { Text(l.titulo) }, containerColor = Card,
            text = {
                if (l.itens.length() == 0) Text("Ninguém aqui 🙂", color = Muted) else
                LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((0 until l.itens.length()).map { l.itens.getJSONObject(it) }) { c ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Fundo).clickable(enabled = c.optString("whatsapp").isNotBlank()) {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + c.optString("whatsapp").filter { it.isDigit() })))
                        }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.optString("nome"), color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(c.optString("servidor").takeIf { it.isNotBlank() && it != "null" },
                                    if (l.pagos) c.optString("quando").take(16) else "vence " + data(c.optString("vencimento"))).joinToString(" · "), color = Muted, fontSize = 12.sp)
                            }
                            Text(real(c.optDouble("valor")), color = Verde, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            })
    }
}

@Composable
private fun Cartao(titulo: String, l: JSONArray?, cor: Color, m: Modifier, abrir: (JSONArray) -> Unit) {
    val lista = l ?: JSONArray()
    var soma = 0.0
    for (i in 0 until lista.length()) soma += lista.getJSONObject(i).optDouble("valor")
    Column(m.clip(RoundedCornerShape(18.dp)).background(Card).clickable { abrir(lista) }.padding(16.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(cor))
        Spacer(Modifier.height(8.dp))
        Text(titulo, color = Muted, fontSize = 13.sp)
        Text("${lista.length()}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        Text(real(soma), color = cor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
