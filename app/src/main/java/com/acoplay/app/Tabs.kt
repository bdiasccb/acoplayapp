package com.acoplay.app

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TABS = listOf("TV", "DESTAQUES", "FILMES", "SÉRIES", "KIDS")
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
    val s = series
    if (s != null) {
        BackHandler { series = null }
        SeriesScreen(x, s, play)
        return
    }
    BackHandler(enabled = tab != 0) { tab = 0 }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 700.dp
        Column(Modifier.fillMaxSize()) {
            TopBar(wide, acc)
            TabBar(wide, tab) { tab = it }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> TvTab(x, wide, tick, play)
                    1 -> HomeTab(x, wide, tick, open, play) { tab = it }
                    2 -> BrowseTab("filmes", x, wide, open) { x.categories(Kind.MOVIE).map { CatEntry(Kind.MOVIE, it, it.name) } }
                    3 -> BrowseTab("series", x, wide, open) { x.categories(Kind.SERIES).map { CatEntry(Kind.SERIES, it, it.name) } }
                    else -> BrowseTab("kids", x, wide, open) { kidsCategories(x) }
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
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(start = pad(wide), end = pad(wide), top = if (wide) 18.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.glass(RoundedCornerShape(16.dp), 0.08f).padding(horizontal = 14.dp, vertical = 8.dp)) {
            AsyncImage(
                model = Panel.logoUrl(ctx), contentDescription = "AcoPlay", contentScale = ContentScale.Fit,
                modifier = Modifier.height(if (wide) 34.dp else 28.dp).widthIn(max = 130.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        if (acc.expire.isNotBlank()) Text("Ativo até " + fmtDate(acc.expire), color = Muted, fontSize = 13.sp)
        if (wide) {
            Spacer(Modifier.width(22.dp))
            Text(clockText(), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TabBar(wide: Boolean, tab: Int, onTab: (Int) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = if (wide) 110.dp else 10.dp, vertical = if (wide) 12.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (wide) 30.dp else 4.dp)
    ) {
        itemsIndexed(TABS) { i, t -> TabText(t, i == tab, wide) { onTab(i) } }
    }
}

@Composable
private fun TabText(text: String, selected: Boolean, wide: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val label: AnnotatedString = if (text == "KIDS") buildAnnotatedString {
        val cs = listOf(Color(0xFFFF5DA2), Color(0xFFFFC93C), Accent, Color(0xFF7BE36B))
        text.forEachIndexed { i, ch -> withStyle(SpanStyle(color = cs[i % cs.size])) { append(ch) } }
    } else AnnotatedString(text)
    Column(
        Modifier.clip(RoundedCornerShape(12.dp))
            .background(if (f) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label, color = if (selected) Accent else Color.White.copy(alpha = 0.85f),
            fontSize = if (wide) 24.sp else 16.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        Box(
            Modifier.padding(top = 4.dp).width(if (selected) 28.dp else 0.dp).height(3.dp)
                .clip(RoundedCornerShape(50)).background(Accent)
        )
    }
}

@Composable
private fun TvTab(x: Xtream, wide: Boolean, tick: Int, play: PlayFn) {
    var cats by remember { mutableStateOf<List<Category>?>(null) }
    var catIdx by rememberSaveable { mutableIntStateOf(0) }
    var chans by remember { mutableStateOf<List<Item>?>(null) }
    var current by remember { mutableStateOf<Item?>(null) }
    var full by remember { mutableStateOf(false) }
    LaunchedEffect(tick) { full = false }
    LaunchedEffect(Unit) {
        cats = withContext(Dispatchers.IO) { runCatching { x.categories(Kind.LIVE) }.getOrDefault(emptyList()) }
    }
    val list = cats
    val cat = list?.getOrNull(catIdx)
    LaunchedEffect(cat) {
        val c = cat ?: return@LaunchedEffect
        chans = null
        val r = withContext(Dispatchers.IO) { runCatching { x.items(Kind.LIVE, c.id) }.getOrDefault(emptyList()) }
        chans = r
        if (current == null) current = r.firstOrNull()
    }
    if (list == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        return
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nenhum canal encontrado.", color = Muted) }
        return
    }
    val cur = current
    val goFull: (Item) -> Unit = { ch ->
        full = true
        play(ch.name, ch.image, x.streamUrl(ch), false)
    }

    val previewArea: @Composable ColumnScope.(Boolean) -> Unit = { w ->
        Box(
            (if (w) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                .clip(RoundedCornerShape(20.dp)).background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
        ) {
            LivePreview(cur?.let { x.streamUrl(it) }, !full, Modifier.fillMaxSize())
            if (cur != null) {
                GlassButton("⛶  Tela cheia", Modifier.align(Alignment.BottomEnd).padding(14.dp)) { goFull(cur) }
            }
        }
        Text(
            cur?.name ?: "", color = Color.White, fontSize = if (w) 24.sp else 18.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp)
        )
    }

    val channelPanel: @Composable (Modifier) -> Unit = { m ->
        Column(m.glass(RoundedCornerShape(22.dp), 0.07f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Lista de Canais", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ArrowBtn("‹") { catIdx = if (catIdx > 0) catIdx - 1 else list.size - 1 }
                Text(
                    cat?.name ?: "", color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ArrowBtn("›") { catIdx = (catIdx + 1) % list.size }
            }
            val cl = chans
            if (cl == null) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(cl) { i, ch ->
                        ChannelRow(i + 1, ch, ch.id == cur?.id) { if (ch.id == cur?.id) goFull(ch) else current = ch }
                    }
                }
            }
            Text(
                "Toque no canal tocando para tela cheia", color = Muted, fontSize = 12.sp,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (wide) {
        Row(
            Modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            channelPanel(Modifier.width(390.dp).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) { previewArea(true) }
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

@Composable
private fun ArrowBtn(text: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(50))
            .background(if (f) Accent else Color.White.copy(alpha = 0.10f))
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (f) Bg else Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun ChannelRow(n: Int, ch: Item, playing: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(
                when {
                    f -> Color.White.copy(alpha = 0.18f)
                    playing -> Accent.copy(alpha = 0.16f)
                    else -> Color.Transparent
                }
            )
            .then(if (f) Modifier.border(2.dp, Accent, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(58.dp, 34.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (ch.image.isNotBlank()) {
                AsyncImage(
                    model = ch.image, contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(3.dp)
                )
            }
        }
        Text(
            if (playing) "▶" else n.toString(), color = if (playing) Accent else Muted,
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(32.dp)
        )
        Text(ch.name, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            LazyColumn(
                Modifier.width(300.dp).fillMaxHeight().padding(start = 40.dp, bottom = 24.dp)
                    .glass(RoundedCornerShape(22.dp), 0.07f),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(catList) { c ->
                    PillButton(c.label, c == sel, Modifier.fillMaxWidth()) { sel = c }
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
                    PillButton(c.label, c == sel, Modifier.glass(RoundedCornerShape(50), 0.06f)) { sel = c }
                }
            }
            ItemGrid(items, kind, false, open, Modifier.weight(1f))
        }
    }
}
