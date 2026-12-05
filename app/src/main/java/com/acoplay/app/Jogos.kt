package com.acoplay.app

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Um jogo do dia (vem pronto do painel). item = canal que transmite (null se não achou). */
data class Jogo(
    val ts: Long, val hora: String, val status: String,
    val casa: String, val fora: String, val escudoCasa: String, val escudoFora: String,
    val golsCasa: Int?, val golsFora: Int?, val campeonato: String, val emblema: String,
    val canalNome: String, val item: Item?
)

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

/** Busca os jogos de hoje no painel e liga cada um ao canal (escolhido no painel, pelo EPG ou pelo nome). */
fun loadJogos(acc: Account): List<Jogo> {
    val arr = JSONArray(Net.get("${acc.host}/player_api.php?username=${enc(acc.user)}&password=${enc(acc.pass)}&action=get_live_streams"))
    val all = ArrayList<Item>()
    val porEpg = HashMap<String, Item>()
    for (i in 0 until arr.length()) {
        val o = arr.getJSONObject(i)
        val it = Item(
            o.optString("stream_id"), o.optString("name"), o.optString("stream_icon"), Kind.LIVE,
            "ts", o.optInt("num"), o.optString("category_id")
        )
        all += it
        val epg = o.optString("epg_channel_id").trim().lowercase(Locale.ROOT)
        if (epg.isNotEmpty() && epg != "null" && !porEpg.containsKey(epg)) porEpg[epg] = it
    }
    val a = JSONArray(Net.get(Config.PANEL + "jogos_r.php"))
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val canal = o.optString("canal")
        val n = normTxt(canal)
        val sid = o.optString("stream_id").trim()
        val item = (if (sid.isEmpty()) null else all.firstOrNull { it.id == sid })
            ?: porEpg[o.optString("epg").trim().lowercase(Locale.ROOT)]
            ?: (if (n.isEmpty()) null else all.firstOrNull { normTxt(it.name) == n } ?: all.firstOrNull { normTxt(it.name).contains(n) })
        Jogo(
            o.optLong("ts"), o.optString("hora"), o.optString("status", "agendado"),
            o.optString("casa"), o.optString("fora"), o.optString("escudo_casa"), o.optString("escudo_fora"),
            if (o.isNull("gols_casa")) null else o.optInt("gols_casa"),
            if (o.isNull("gols_fora")) null else o.optInt("gols_fora"),
            o.optString("campeonato"), o.optString("emblema"), canal, item
        )
    }.sortedBy { it.ts }
}

@Composable
fun JogosTab(x: Xtream, acc: Account, wide: Boolean) {
    val ctx = LocalContext.current
    var jogos by remember { mutableStateOf<List<Jogo>?>(null) }
    // Carrega e atualiza sozinho a cada 2 minutos (placar)
    LaunchedEffect(Unit) {
        while (true) {
            val r = withContext(Dispatchers.IO) { runCatching { loadJogos(acc) }.getOrNull() }
            if (r != null || jogos == null) jogos = r ?: emptyList()
            delay(120_000)
        }
    }
    val list = jogos
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CircularProgressIndicator(color = Accent)
                Text("Carregando os jogos de hoje...", color = Muted)
            }
        }
        return
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum jogo hoje.", color = Muted) }
        return
    }
    val openLive: (Jogo) -> Unit = { j ->
        val ch = j.item
        if (ch == null) {
            Toast.makeText(ctx, "Canal deste jogo ainda não definido.", Toast.LENGTH_SHORT).show()
        } else {
            ctx.startActivity(
                Intent(ctx, LiveActivity::class.java)
                    .putExtra("host", acc.host).putExtra("user", acc.user).putExtra("pass", acc.pass)
                    .putExtra("cat", ch.cat).putExtra("id", ch.id)
            )
        }
    }
    val hoje = remember { SimpleDateFormat("EEEE, dd/MM", Locale("pt", "BR")).format(Date()).replaceFirstChar { it.uppercase() } }
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (wide) 2 else 1),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = if (wide) 32.dp else 14.dp, end = if (wide) 32.dp else 14.dp, top = 6.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Jogos de hoje", color = Color.White, fontSize = if (wide) 22.sp else 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(hoje, color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        items(list) { j -> JogoCard(j, wide) { openLive(j) } }
    }
}

/** Escudo/emblema (aceita PNG e SVG). */
@Composable
private fun Escudo(url: String, size: Dp) {
    val ctx = LocalContext.current
    Box(
        Modifier.size(size).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = remember(url) { ImageRequest.Builder(ctx).data(url).decoderFactory(SvgDecoder.Factory()).build() },
                contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(size * 0.16f)
            )
        }
    }
}

@Composable
private fun JogoCard(j: Jogo, wide: Boolean, onClick: () -> Unit) {
    val (rotulo, cor) = when (j.status) {
        "aovivo" -> "AO VIVO" to Color(0xFFE5484D)
        "intervalo" -> "INTERVALO" to Color(0xFFF5A524)
        "encerrado" -> "ENCERRADO" to Color(0xFF64748B)
        "adiado", "cancelado" -> "ADIADO" to Color(0xFF64748B)
        else -> "HOJE" to Accent2
    }
    val temPlacar = j.golsCasa != null && j.golsFora != null && j.status != "agendado"
    val escudo = if (wide) 64.dp else 54.dp
    FocusBox(RoundedCornerShape(22.dp), Modifier.fillMaxWidth().panel(RoundedCornerShape(22.dp)), onClick) { _ ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (j.emblema.isNotBlank()) Escudo(j.emblema, 22.dp)
                Text(
                    j.campeonato.ifBlank { "Futebol" }, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Text(
                    rotulo, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(cor).padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Escudo(j.escudoCasa, escudo)
                    Text(j.casa, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
                Column(Modifier.width(if (wide) 120.dp else 100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (temPlacar) {
                        Text("${j.golsCasa}  x  ${j.golsFora}", color = Color.White, fontSize = if (wide) 32.sp else 28.sp, fontWeight = FontWeight.ExtraBold)
                        Text(j.hora, color = Muted, fontSize = 13.sp)
                    } else {
                        Text(j.hora, color = Color.White, fontSize = if (wide) 32.sp else 28.sp, fontWeight = FontWeight.ExtraBold)
                        Text("vs", color = Muted, fontSize = 13.sp)
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Escudo(j.escudoFora, escudo)
                    Text(j.fora, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.06f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val ch = j.item
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(if (ch != null) Accent else Color(0xFF64748B)))
                Text(
                    if (ch != null) "Assistir em ${ch.name}" else "Canal ainda não definido",
                    color = if (ch != null) Color.White else Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
