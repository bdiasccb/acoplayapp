package com.acoplay.app

import android.content.Intent
import android.util.Base64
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Um jogo do dia. item = canal que transmite (null se não achou o canal na lista). */
data class Jogo(val ts: Long, val hora: String, val titulo: String, val sub: String, val canalNome: String, val item: Item?)

private val SPORT_RX = Regex(
    "esporte|sport|futebol|premiere|espn|combate|dazn|ufc|nba|brasileir|libertadores|champions|copa|goat|caz[eé]",
    RegexOption.IGNORE_CASE
)
private val MATCH_RX = Regex("\\s(x|vs\\.?|×)\\s", RegexOption.IGNORE_CASE)

private fun norm(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

private fun hhmm(ts: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts * 1000))

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

/** Jogos do guia (EPG) de um canal de esporte, entre from e to (segundos). */
private fun epgJogos(acc: Account, ch: Item, from: Long, to: Long): List<Jogo> {
    val url = "${acc.host}/player_api.php?username=${enc(acc.user)}&password=${enc(acc.pass)}" +
        "&action=get_short_epg&stream_id=${enc(ch.id)}&limit=8"
    val a = JSONObject(Net.get(url)).optJSONArray("epg_listings") ?: return emptyList()
    val out = mutableListOf<Jogo>()
    for (i in 0 until a.length()) {
        val e = a.getJSONObject(i)
        val raw = e.optString("title")
        val t = runCatching { String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(raw).trim()
        val ts = e.optString("start_timestamp").toLongOrNull() ?: continue
        if (ts < from || ts > to || !MATCH_RX.containsMatchIn(" $t ")) continue
        out += Jogo(ts, hhmm(ts), t, "", ch.name, ch)
    }
    return out
}

/** Junta os jogos do painel com os encontrados no EPG dos canais de esporte. */
suspend fun loadJogos(acc: Account, x: Xtream): List<Jogo> = coroutineScope {
    val all = runCatching { x.allLive() }.getOrDefault(emptyList())

    // 1) Jogos cadastrados no painel
    val manual = runCatching {
        val a = JSONArray(Net.get(Config.PANEL + "jogos_r.php"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val canal = o.optString("canal")
            val n = norm(canal)
            val item = if (n.isEmpty()) null
            else all.firstOrNull { norm(it.name) == n } ?: all.firstOrNull { norm(it.name).contains(n) }
            Jogo(
                o.optLong("ts"), o.optString("hora"),
                o.optString("casa") + " x " + o.optString("fora"), o.optString("campeonato"), canal, item
            )
        }
    }.getOrDefault(emptyList())

    // 2) Jogos no guia dos canais de esporte (de 3h atrás até o fim do dia)
    val now = System.currentTimeMillis() / 1000
    val end = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59)
    }.timeInMillis / 1000
    val sportCats = runCatching { x.categories(Kind.LIVE) }.getOrDefault(emptyList())
        .filter { SPORT_RX.containsMatchIn(it.name) }.map { it.id }.toSet()
    val sportChans = all.filter { it.cat in sportCats || SPORT_RX.containsMatchIn(it.name) }.take(80)
    val sem = Semaphore(8)
    val auto = sportChans.map { ch ->
        async(Dispatchers.IO) {
            sem.withPermit { runCatching { epgJogos(acc, ch, now - 3 * 3600, end) }.getOrDefault(emptyList()) }
        }
    }.awaitAll().flatten()

    // Painel primeiro; tira repetidos (mesmo jogo em vários canais fica só uma vez)
    val seen = HashSet<String>()
    (manual + auto).filter { seen.add(norm(it.titulo)) }.sortedBy { it.ts }
}

@Composable
fun JogosTab(x: Xtream, acc: Account, wide: Boolean) {
    val ctx = LocalContext.current
    var jogos by remember { mutableStateOf<List<Jogo>?>(null) }
    LaunchedEffect(Unit) {
        jogos = withContext(Dispatchers.IO) { runCatching { loadJogos(acc, x) }.getOrDefault(emptyList()) }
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
                        if (ch != null) ch.name else "Canal não encontrado", color = if (ch != null) Color.White else Muted,
                        fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(170.dp)
                    )
                }
            }
        }
    }
}
