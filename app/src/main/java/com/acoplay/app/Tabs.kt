package com.acoplay.app

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TABS = listOf("TV", "JOGOS", "DESTAQUES", "FILMES", "SÉRIES", "KIDS")
private val KIDS_RX = Regex("kid|infantil|desenho|anima|crian|cartoon|disney|nick|baby|junior|pixar", RegexOption.IGNORE_CASE)

data class CatEntry(val kind: Kind, val cat: Category, val label: String)

@Composable
fun MainScreen(x: Xtream, acc: Account, tick: Int, play: PlayFn) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var series by remember { mutableStateOf<Item?>(null) }
    val open: (Item) -> Unit = { item ->
        if (item.kind == Kind.SERIES) series = item
        else play(item.name, item.image, x.streamUrl(item), item.kind == Kind.MOVIE)
    }
    BackHandler(enabled = series == null && tab != 0) { tab = 0 }

    AuroraBackground {
        val s = series
        if (s != null) {
            BackHandler { series = null }
            SeriesScreen(x, s, play)
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth > 700.dp
                Column(Modifier.fillMaxSize()) {
                    TopBar(wide, acc)
                    TabBar(wide, tab) { tab = it }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (tab) {
                            0 -> TvTab(x, acc, wide, tick)
                            1 -> JogosTab(x, acc, wide)
                            2 -> HomeTab(x, wide, tick, open, play) { tab = 3 }
                            3 -> BrowseTab("filmes", x, wide, open) { x.categories(Kind.MOVIE).map { CatEntry(Kind.MOVIE, it, it.name) } }
                            4 -> BrowseTab("series", x, wide, open) { x.categories(Kind.SERIES).map { CatEntry(Kind.SERIES, it, it.name) } }
                            else -> BrowseTab("kids", x, wide, open) { kidsCategories(x) }
                        }
                    }
                }
            }
        }
    }
}

private fun kidsCategories(x: Xtream): List<CatEntry> {
    val out = mutableListOf<CatEntry>()
    for ((k, label) in listOf(Kind.MOVIE to "Filmes", Kind.SERIES to "Séries", Kind.LIVE to "Canais")) {
        runCatching { x.categories(k) }.getOrDefault(emptyList())
            .filter { KIDS_RX.containsMatchIn(it.name) }
            .forEach { out += CatEntry(k, it, "$label · ${it.name}") }
    }
    return out
}

private fun fmtDate(d: String): String = d.split("-").let { if (it.size == 3) "${it[2]}/${it[1]}/${it[0]}" else d }

@Composable
private fun TopBar(wide: Boolean, acc: Account) {
    val hoje = remember { SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR")).format(Date()).replaceFirstChar { it.uppercase() } }
    Row(
        Modifier.fillMaxWidth().padding(start = pad(wide), end = pad(wide), top = if (wide) 20.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandLogo(Modifier.height(if (wide) 54.dp else 36.dp).widthIn(max = if (wide) 200.dp else 130.dp))
        Spacer(Modifier.weight(1f))
        if (acc.expire.isNotBlank()) {
            Row(
                Modifier.panel(RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFF4ADE80)))
                Text("Ativo até " + fmtDate(acc.expire), color = Color.White, fontSize = if (wide) 14.sp else 12.sp)
            }
        }
        if (wide) {
            Spacer(Modifier.width(24.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(clockText(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(hoje, color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun TabBar(wide: Boolean, tab: Int, onTab: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = if (wide) 14.dp else 8.dp), contentAlignment = Alignment.Center) {
        LazyRow(
            Modifier.panel(RoundedCornerShape(50)).padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(if (wide) 6.dp else 2.dp)
        ) {
            itemsIndexed(TABS) { i, t -> TabText(t, i == tab, wide) { onTab(i) } }
        }
    }
}

@Composable
private fun TabText(text: String, selected: Boolean, wide: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(50)
    val label: AnnotatedString = if (text == "KIDS" && !selected) buildAnnotatedString {
        val cs = listOf(Color(0xFFFF5DA2), Color(0xFFFFC93C), Accent, Color(0xFF7BE36B))
        text.forEachIndexed { i, ch -> withStyle(SpanStyle(color = cs[i % cs.size])) { append(ch) } }
    } else AnnotatedString(text)
    Box(
        Modifier.clip(shape)
            .then(
                when {
                    selected -> Modifier.background(BrandBrush)
                    f -> Modifier.background(Color.White.copy(alpha = 0.14f))
                    else -> Modifier
                }
            )
            .then(if (f) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = if (wide) 26.dp else 12.dp, vertical = if (wide) 10.dp else 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (selected) Bg else Color.White.copy(alpha = 0.88f),
            fontSize = if (wide) 20.sp else 14.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
        )
    }
}

/** Aba TV: lista de canais à esquerda e o canal tocando ao lado. OK no canal tocando abre a tela cheia. */
@Composable
private fun TvTab(x: Xtream, acc: Account, wide: Boolean, tick: Int) {
    val ctx = LocalContext.current
    var chans by remember { mutableStateOf<List<Item>?>(null) }
    var current by remember { mutableStateOf<Item?>(null) }
    var full by remember { mutableStateOf(false) }
    var epg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tick) { full = false }
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { runCatching { x.allLive() }.getOrDefault(emptyList()) }
        chans = r
        if (current == null) current = r.firstOrNull()
    }
    val curId = current?.id
    LaunchedEffect(curId) {
        epg = null
        val id = curId ?: return@LaunchedEffect
        epg = withContext(Dispatchers.IO) { runCatching { x.shortEpg(id) }.getOrNull() }
    }
    val list = chans
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        return
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum canal encontrado.", color = Muted) }
        return
    }
    val cur = current
    val openLive: (Item) -> Unit = { ch ->
        full = true
        ctx.startActivity(
            Intent(ctx, LiveActivity::class.java)
                .putExtra("host", acc.host).putExtra("user", acc.user).putExtra("pass", acc.pass)
                .putExtra("cat", ch.cat).putExtra("id", ch.id)
        )
    }
    val shape = RoundedCornerShape(24.dp)

    val previewArea: @Composable ColumnScope.(Boolean) -> Unit = { w ->
        Box(
            (if (w) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                .clip(shape).background(Color.Black)
                .border(2.dp, Brush.linearGradient(listOf(Accent, Blue.copy(alpha = 0.6f), Accent2)), shape)
        ) {
            LivePreview(cur?.let { x.streamUrl(it) }, !full, Modifier.fillMaxSize())
            if (cur != null) {
                GlassButton("⛶  Tela cheia", Modifier.align(Alignment.BottomEnd).padding(16.dp)) { openLive(cur) }
            }
        }
        val e = epg
        Row(
            Modifier.fillMaxWidth().panel(RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = if (w) 14.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    cur?.name ?: "", color = Color.White, fontSize = if (w) 22.sp else 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    e ?: "Sem informação de programação", color = Muted, fontSize = if (w) 15.sp else 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                "AO VIVO", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFE5484D)).padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }

    val channelPanel: @Composable (Modifier) -> Unit = { m ->
        Column(m.panel(shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Lista de Canais", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${list.size} canais", color = Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(list) { i, ch ->
                    LiveChannelRow(if (ch.num > 0) ch.num else i + 1, ch, ch.id == cur?.id) {
                        if (ch.id == cur?.id) openLive(ch) else current = ch
                    }
                }
            }
            Text(
                "OK no canal tocando abre a tela cheia", color = Muted, fontSize = 12.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (wide) {
        Row(
            Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, bottom = 26.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            channelPanel(Modifier.width(400.dp).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) { previewArea(true) }
        }
    } else {
        Column(
            Modifier.fillMaxSize().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            previewArea(false)
            channelPanel(Modifier.fillMaxWidth().weight(1f))
        }
    }
}

/** Prévia do canal ao vivo dentro da tela (sem controles). */
@OptIn(UnstableApi::class)
@Composable
fun LivePreview(url: String?, active: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val player = remember {
        val http = DefaultHttpDataSource.Factory().setUserAgent("AcoPlay").setAllowCrossProtocolRedirects(true)
        ExoPlayer.Builder(ctx).setMediaSourceFactory(DefaultMediaSourceFactory(ctx).setDataSourceFactory(http)).build()
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) player.pause()
            else if (e == Lifecycle.Event.ON_START) player.play()
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            player.release()
        }
    }
    LaunchedEffect(url, active) {
        if (url == null || !active) {
            player.stop()
            return@LaunchedEffect
        }
        player.setMediaItem(MediaItem.fromUri(url))
        player.playWhenReady = true
        player.prepare()
    }
    AndroidView(
        factory = {
            PlayerView(it).apply {
                useController = false
                this.player = player
                setShutterBackgroundColor(android.graphics.Color.BLACK)
            }
        },
        modifier = modifier
    )
}

@Composable
private fun BrowseTab(key: String, x: Xtream, wide: Boolean, open: (Item) -> Unit, loader: () -> List<CatEntry>) {
    var cats by remember(key) { mutableStateOf<List<CatEntry>?>(null) }
    var sel by remember(key) { mutableStateOf<CatEntry?>(null) }
    var items by remember(key) { mutableStateOf<List<Item>?>(null) }
    LaunchedEffect(key) {
        val c = withContext(Dispatchers.IO) { runCatching { loader() }.getOrDefault(emptyList()) }
        cats = c
        sel = c.firstOrNull()
    }
    LaunchedEffect(key, sel) {
        val c = sel ?: return@LaunchedEffect
        items = null
        items = withContext(Dispatchers.IO) { runCatching { x.items(c.kind, c.cat.id) }.getOrDefault(emptyList()) }
    }

    val catList = cats
    if (catList == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        return
    }
    if (catList.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(if (key == "kids") "Nenhuma categoria infantil encontrada." else "Nada por aqui ainda.", color = Muted)
        }
        return
    }
    val kind = sel?.kind ?: Kind.MOVIE

    if (wide) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.width(310.dp).fillMaxHeight().padding(start = 40.dp, bottom = 26.dp)
                    .panel(RoundedCornerShape(24.dp)).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Categorias", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(catList) { c ->
                        PillButton(c.label, c == sel, Modifier.fillMaxWidth()) { sel = c }
                    }
                }
            }
            ItemGrid(items, kind, true, open, Modifier.weight(1f))
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(catList) { c ->
                    PillButton(c.label, c == sel, Modifier.panel(RoundedCornerShape(50))) { sel = c }
                }
            }
            ItemGrid(items, kind, false, open, Modifier.weight(1f))
        }
    }
}
