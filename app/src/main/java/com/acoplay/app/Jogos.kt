package com.acoplay.app

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** Um jogo do dia. item = canal que transmite (null se não achou o canal na lista). */
data class Jogo(val ts: Long, val hora: String, val titulo: String, val sub: String, val canalNome: String, val item: Item?)

private fun norm(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

/**
 * Jogos de hoje: o painel lê o guia EPG (XMLTV) do servidor e manda a lista pronta.
 * Aqui só ligamos cada jogo ao canal da lista, pelo código do EPG (ou pelo nome do canal).
 */
fun loadJogos(acc: Account): List<Jogo> {
    // Canais da lista, com o código do EPG de cada um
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
    val lista = (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val canal = o.optString("canal")
        val n = norm(canal)
        val item = porEpg[o.optString("epg").trim().lowercase(Locale.ROOT)]
            ?: (if (n.isEmpty()) null else all.firstOrNull { norm(it.name) == n } ?: all.firstOrNull { norm(it.name).contains(n) })
        Jogo(o.optLong("ts"), o.optString("hora"), o.optString("titulo"), o.optString("campeonato"), canal, item)
    }
    // Mesmo jogo em vários canais: fica uma vez só (dando preferência ao que achou o canal)
    val seen = HashSet<String>()
    return lista.sortedBy { if (it.item != null) 0 else 1 }.filter { seen.add(norm(it.titulo)) }.sortedBy { it.ts }
}

@Composable
fun JogosTab(x: Xtream, acc: Account, wide: Boolean) {
    val ctx = LocalContext.current
    var jogos by remember { mutableStateOf<List<Jogo>?>(null) }
    LaunchedEffect(Unit) {
        jogos = withContext(Dispatchers.IO) { runCatching { loadJogos(acc) }.getOrDefault(emptyList()) }
    }
    val list = jogos
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CircularProgressIndicator(color = Accent)
                Text("Procurando os jogos de hoje...", color = Muted)
            }
        }
        return
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum jogo encontrado hoje.", color = Muted) }
        return
    }
    val openLive: (Item) -> Unit = { ch ->
        ctx.startActivity(
            Intent(ctx, LiveActivity::class.java)
                .putExtra("host", acc.host).putExtra("user", acc.user).putExtra("pass", acc.pass)
                .putExtra("cat", ch.cat).putExtra("id", ch.id)
        )
    }
    val now = System.currentTimeMillis() / 1000
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = if (wide) 110.dp else 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Jogos de hoje", color = Color.White, fontSize = if (wide) 22.sp else 18.sp, fontWeight = FontWeight.Bold)
        }
        items(list) { j ->
            val live = j.ts in (now - 2 * 3600)..now
            JogoCard(j, live, wide) { j.item?.let(openLive) }
        }
    }
}

@Composable
private fun JogoCard(j: Jogo, live: Boolean, wide: Boolean, onClick: () -> Unit) {
    FocusBox(RoundedCornerShape(20.dp), Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), 0.07f), onClick) { _ ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(Modifier.width(if (wide) 90.dp else 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(j.hora, color = Accent, fontSize = if (wide) 24.sp else 18.sp, fontWeight = FontWeight.Bold)
                if (live) {
                    Text(
                        "AO VIVO", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(50))
                            .background(Color(0xFFE5484D)).padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    j.titulo, color = Color.White, fontSize = if (wide) 20.sp else 16.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (j.sub.isNotBlank()) Text(j.sub, color = Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val ch = j.item
                Box(
                    Modifier.size(64.dp, 38.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (ch != null && ch.image.isNotBlank()) {
                        AsyncImage(
                            model = ch.image, contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(3.dp)
                        )
                    }
                }
                if (wide) {
                    Text(
                        ch?.name ?: j.canalNome.ifBlank { "Canal não encontrado" }, color = if (ch != null) Color.White else Muted,
                        fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(170.dp)
                    )
                }
            }
        }
    }
}
