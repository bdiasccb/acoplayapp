package com.acoplay.app

import android.app.Activity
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.lazy.grid.items as gridItems

private val TABS = listOf("TV", "FILMES", "SÉRIES", "DESTAQUES", "JOGOS", "KIDS")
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
                            1 -> BrowseTab("filmes", x, acc, wide, open) { x.categories(Kind.MOVIE).map { CatEntry(Kind.MOVIE, it, it.name) } }
                            2 -> BrowseTab("series", x, acc, wide, open) { x.categories(Kind.SERIES).map { CatEntry(Kind.SERIES, it, it.name) } }
                            3 -> HomeTab(x, wide, tick, open, play) { tab = 1 }
                            4 -> JogosTab(x, acc, wide)
                            else -> BrowseTab("kids", x, acc, wide, open) { kidsCategories(x) }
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
private fun ExitButton() {
    val ctx = LocalContext.current
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    Text(
        "Sair", color = if (f) Bg else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50))
            .background(if (f) Color(0xFFE5484D) else Color.White.copy(alpha = 0.10f))
            .then(if (f) Modifier.border(2.dp, Color.White, RoundedCornerShape(50)) else Modifier)
            .clickable(interactionSource = src, indication = null) { (ctx as? Activity)?.finishAffinity() }
            .padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
private fun TopBar(wide: Boolean, acc: Account) {
    val hoje = remember { SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR")).format(Date()).replaceFirstChar { it.uppercase() } }
    Row(
        Modifier.fillMaxWidth().padding(start = pad(wide), end = pad(wide), top = if (wide) 16.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandLogo(Modifier.height(if (wide) 50.dp else 34.dp).widthIn(max = if (wide) 190.dp else 120.dp))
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
        Spacer(Modifier.width(if (wide) 24.dp else 8.dp))
        if (wide) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(clockText(), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(hoje, color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                ExitButton()
            }
        } else {
            ExitButton()
        }
    }
}

@Composable
private fun TabBar(wide: Boolean, tab: Int, onTab: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = if (wide) 10.dp else 8.dp), contentAlignment = Alignment.Center) {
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
            .padding(horizontal = if (wide) 24.dp else 12.dp, vertical = if (wide) 9.dp else 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (selected) Bg else Color.White.copy(alpha = 0.88f),
            fontSize = if (wide) 18.sp else 14.sp, fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
        )
    }
}

/** Aba TV: lista de canais à esquerda (com lupa) e o canal tocando ao lado. OK no canal tocando abre a tela cheia. */
@Composable
private fun TvTab(x: Xtream, acc: Account, wide: Boolean, tick: Int) {
    val ctx = LocalContext.current
    var chans by remember { mutableStateOf<List<Item>?>(null) }
    var current by remember { mutableStateOf<Item?>(null) }
    var full by remember { mutableStateOf(false) }
    var epg by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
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
    val all = chans
    if (all == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        return
    }
    if (all.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum canal encontrado.", color = Muted) }
        return
    }
    val nq = normTxt(q)
    val list = if (searching && nq.isNotEmpty()) all.filter { normTxt(it.name).contains(nq) } else all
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
            Modifier.fillMaxWidth().panel(RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = if (w) 12.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    cur?.name ?: "", color = Color.White, fontSize = if (w) 20.sp else 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    e ?: "Sem informação de programação", color = Muted, fontSize = if (w) 14.sp else 13.sp,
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
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Lista de Canais", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("${list.size} canais", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                IconBtn(active = searching, onClick = { searching = !searching; if (!searching) q = "" }) { c -> SearchIcon(c) }
            }
            if (searching) SearchField(q, { q = it }, "Pesquisar canal", Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(list) { i, ch ->
                    LiveChannelRow(if (ch.num > 0) ch.num else i + 1, ch, ch.id == cur?.id) {
                        if (ch.id == cur?.id) openLive(ch) else current = ch
                    }
                }
            }
        }
    }

    if (wide) {
        Row(
            Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            channelPanel(Modifier.width(360.dp).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) { previewArea(true) }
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
        val http = DefaultHttpDataSource.Factory().setUserAgent(Config.UA).setAllowCrossProtocolRedirects(true)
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

/** Filmes, Séries e Kids: categorias à esquerda (com lupa) e grade de capas (5 por fileira na TV). */
@Composable
private fun BrowseTab(key: String, x: Xtream, acc: Account, wide: Boolean, open: (Item) -> Unit, loader: () -> List<CatEntry>) {
    var cats by remember(key) { mutableStateOf<List<CatEntry>?>(null) }
    var sel by remember(key) { mutableStateOf<CatEntry?>(null) }
    var items by remember(key) { mutableStateOf<List<Item>?>(null) }
    var searching by remember(key) { mutableStateOf(false) }
    var q by remember(key) { mutableStateOf("") }
    var results by remember(key) { mutableStateOf<List<Item>?>(null) }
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
    LaunchedEffect(key, q, searching, catList) {
        if (!searching || normTxt(q).length < 2 || catList == null) {
            results = null
            return@LaunchedEffect
        }
        delay(450)
        results = null
        val kinds = catList.map { it.kind }.distinct()
        val permitidos = if (key == "kids") catList.map { it.kind to it.cat.id }.toSet() else null
        results = withContext(Dispatchers.IO) {
            kinds.flatMap { k -> runCatching { searchAll(acc, k, q) }.getOrDefault(emptyList()) }
                .filter { permitidos == null || (it.kind to it.cat) in permitidos }
        }
    }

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
    val showSearch = searching && normTxt(q).length >= 2
    val shown = if (showSearch) results else items
    val toggleSearch = { searching = !searching; if (!searching) q = "" }
    val hint = when (key) {
        "filmes" -> "Pesquisar filme"
        "series" -> "Pesquisar série"
        else -> "Pesquisar no Kids"
    }

    if (wide) {
        Row(Modifier.fillMaxSize()) {
            Column(
                Modifier.width(260.dp).fillMaxHeight().padding(start = 32.dp, bottom = 22.dp)
                    .panel(RoundedCornerShape(24.dp)).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 10.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Categorias", color = Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconBtn(active = searching, onClick = toggleSearch) { c -> SearchIcon(c) }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(catList) { c ->
                        PillButton(c.label, !showSearch && c == sel, Modifier.fillMaxWidth()) { sel = c; searching = false; q = "" }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                if (searching) SearchField(q, { q = it }, hint, Modifier.fillMaxWidth().padding(start = 22.dp, end = 32.dp, bottom = 4.dp))
                CardGrid(shown, true, open, Modifier.weight(1f), if (showSearch) "Nada encontrado." else "Nada nesta categoria.")
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LazyRow(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(catList) { c ->
                        PillButton(c.label, !showSearch && c == sel, Modifier.panel(RoundedCornerShape(50))) { sel = c; searching = false; q = "" }
                    }
                }
                Spacer(Modifier.width(8.dp))
                IconBtn(active = searching, onClick = toggleSearch) { c -> SearchIcon(c) }
            }
            if (searching) SearchField(q, { q = it }, hint, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp))
            CardGrid(shown, false, open, Modifier.weight(1f), if (showSearch) "Nada encontrado." else "Nada nesta categoria.")
        }
    }
}

@Composable
private fun CardGrid(list: List<Item>?, wide: Boolean, open: (Item) -> Unit, modifier: Modifier, emptyMsg: String) {
    if (list == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        return
    }
    if (list.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(emptyMsg, color = Muted) }
        return
    }
    val allLive = list.all { it.kind == Kind.LIVE }
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (wide) (if (allLive) 4 else 5) else (if (allLive) 2 else 3)),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = if (wide) 22.dp else 14.dp, end = if (wide) 32.dp else 14.dp, top = 10.dp, bottom = 22.dp),
        horizontalArrangement = Arrangement.spacedBy(if (wide) 16.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 12.dp)
    ) {
        gridItems(list) { item -> GridCard(item.name, item.image, item.kind == Kind.LIVE) { open(item) } }
    }
}
