package com.acoplay.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** TV em tela cheia: ↑↓ troca de canal, OK/← abre o painel de categorias e canais. */
class LiveActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val acc = Account(
            intent.getStringExtra("host") ?: "", intent.getStringExtra("user") ?: "",
            intent.getStringExtra("pass") ?: "", "", ""
        )
        val cat = intent.getStringExtra("cat") ?: ""
        val id = intent.getStringExtra("id") ?: ""
        setContent {
            val x = remember { Xtream(acc) }
            LiveScreen(x, cat, id)
        }
    }
}

@Composable
private fun LiveScreen(x: Xtream, startCat: String, startId: String) {
    var cats by remember { mutableStateOf<List<Category>>(emptyList()) }
    val chans = remember { mutableStateMapOf<String, List<Item>>() }
    var playCat by remember { mutableStateOf(startCat) }
    var playId by remember { mutableStateOf(startId) }
    var browseCat by remember { mutableStateOf(startCat) }
    var panel by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(true) }
    var infoTick by remember { mutableIntStateOf(0) }
    var epg by remember { mutableStateOf<String?>(null) }
    val rootFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        val c = withContext(Dispatchers.IO) { runCatching { x.categories(Kind.LIVE) }.getOrDefault(emptyList()) }
        cats = c
        if (playCat.isBlank()) {
            playCat = c.firstOrNull()?.id ?: ""
            browseCat = playCat
        }
    }
    LaunchedEffect(playCat) {
        if (playCat.isNotBlank() && chans[playCat] == null) {
            chans[playCat] = withContext(Dispatchers.IO) { runCatching { x.items(Kind.LIVE, playCat) }.getOrDefault(emptyList()) }
        }
    }
    LaunchedEffect(browseCat) {
        if (browseCat.isNotBlank() && chans[browseCat] == null) {
            chans[browseCat] = withContext(Dispatchers.IO) { runCatching { x.items(Kind.LIVE, browseCat) }.getOrDefault(emptyList()) }
        }
    }

    val playList = chans[playCat].orEmpty()
    val playIdx = playList.indexOfFirst { it.id == playId }
    val current = playList.getOrNull(playIdx)
    LaunchedEffect(playList) {
        if (playIdx < 0 && playList.isNotEmpty()) playId = playList[0].id
    }
    LaunchedEffect(playId) {
        epg = null
        if (playId.isNotBlank()) epg = withContext(Dispatchers.IO) { runCatching { x.shortEpg(playId) }.getOrNull() }
    }
    LaunchedEffect(playId, infoTick) {
        info = true
        delay(5000)
        info = false
    }
    LaunchedEffect(panel) {
        if (!panel) {
            delay(60)
            runCatching { rootFocus.requestFocus() }
        }
    }

    val zap: (Int) -> Unit = { d ->
        if (playList.isNotEmpty()) {
            val i = if (playIdx < 0) 0 else (playIdx + d + playList.size) % playList.size
            playId = playList[i].id
        }
    }
    val openPanel: () -> Unit = {
        browseCat = playCat
        panel = true
    }

    BackHandler(enabled = panel) { panel = false }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { if (panel) panel = false else openPanel() } }
            .onKeyEvent { e ->
                if (panel || e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionUp, Key.ChannelUp -> { zap(-1); true }
                    Key.DirectionDown, Key.ChannelDown -> { zap(1); true }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Menu, Key.DirectionLeft -> { openPanel(); true }
                    Key.DirectionRight -> { infoTick++; true }
                    else -> false
                }
            }
            .focusRequester(rootFocus)
            .focusable()
    ) {
        LivePreview(current?.let { x.streamUrl(it) }, true, Modifier.fillMaxSize())

        AnimatedVisibility(
            info && !panel && current != null, Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(), exit = fadeOut()
        ) {
            if (current != null) InfoBar(current, playIdx + 1, cats.firstOrNull { it.id == playCat }?.name ?: "", epg)
        }

        AnimatedVisibility(
            panel,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut()
        ) {
            ChannelPanel(
                cats = cats,
                browseCat = browseCat,
                onBrowse = { browseCat = it },
                chans = chans[browseCat],
                playId = playId,
                onPlay = { ch ->
                    playCat = browseCat
                    playId = ch.id
                    panel = false
                }
            )
        }
    }
}

@Composable
private fun ChannelPanel(
    cats: List<Category>,
    browseCat: String,
    onBrowse: (String) -> Unit,
    chans: List<Item>?,
    playId: String,
    onPlay: (Item) -> Unit
) {
    val chFocus = remember { FocusRequester() }
    val catState = rememberLazyListState()
    val chState = rememberLazyListState()
    var opened by remember { mutableStateOf(false) }
    val target = chans?.indexOfFirst { it.id == playId }?.takeIf { it >= 0 } ?: 0
    LaunchedEffect(chans != null) {
        if (opened || chans == null) return@LaunchedEffect
        val ci = cats.indexOfFirst { it.id == browseCat }
        if (ci >= 0) catState.scrollToItem(ci)
        if (chans.isNotEmpty()) chState.scrollToItem(target)
        delay(80)
        runCatching { chFocus.requestFocus() }
        opened = true
    }

    Row(
        Modifier.fillMaxHeight()
            .background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.94f), Color.Black.copy(alpha = 0.82f), Color.Transparent)))
            .padding(start = 28.dp, top = 28.dp, bottom = 28.dp, end = 60.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.width(270.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Categorias", color = Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            LazyColumn(state = catState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(cats) { _, c ->
                    PanelRow(
                        text = c.name, selected = c.id == browseCat,
                        onFocus = { onBrowse(c.id) }, onClick = { onBrowse(c.id) }
                    )
                }
            }
        }
        Column(
            Modifier.width(440.dp).fillMaxHeight().glass(RoundedCornerShape(22.dp), 0.06f).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                cats.firstOrNull { it.id == browseCat }?.name ?: "Lista de Canais", color = Accent, fontSize = 17.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, top = 4.dp)
            )
            if (chans == null) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
            } else {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), state = chState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(chans) { i, ch ->
                        LiveChannelRow(
                            n = if (ch.num > 0) ch.num else i + 1, ch = ch, playing = ch.id == playId,
                            modifier = if (i == target) Modifier.focusRequester(chFocus) else Modifier,
                            onClick = { onPlay(ch) }
                        )
                    }
                }
            }
            Text("↑↓ canais   ← categorias   OK assistir", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun PanelRow(text: String, selected: Boolean, onFocus: () -> Unit, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(
                when {
                    f -> Accent
                    selected -> Color.White.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
            )
            .onFocusChanged { if (it.isFocused) onFocus() }
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Text(
            text, color = if (f) Bg else Color.White, fontSize = 16.sp,
            fontWeight = if (selected || f) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** Linha de canal: logo, número (ou ▶ se está tocando) e nome. */
@Composable
fun LiveChannelRow(n: Int, ch: Item, playing: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().clip(shape)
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
            Modifier.size(60.dp, 36.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)),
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
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(40.dp)
        )
        Text(ch.name, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoBar(ch: Item, n: Int, catName: String, epg: String?) {
    Row(
        Modifier.padding(28.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Color.Black.copy(alpha = 0.75f))
            .padding(horizontal = 22.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            Modifier.size(96.dp, 56.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (ch.image.isNotBlank()) {
                AsyncImage(model = ch.image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
            }
        }
        Text((if (ch.num > 0) ch.num else n).toString(), color = Accent, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f)) {
            Text(ch.name, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(epg ?: catName, color = Muted, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(clockText(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}
