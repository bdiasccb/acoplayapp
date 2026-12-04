package com.acoplay.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

typealias PlayFn = (name: String, image: String, url: String, save: Boolean) -> Unit

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AcoApp(resumeTick.intValue, this::play) }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
    }

    private fun play(name: String, image: String, url: String, save: Boolean) {
        if (url.isBlank()) return
        if (save) History.add(this, name, image, url)
        startActivity(Intent(this, PlayerActivity::class.java).putExtra("url", url))
    }
}

private sealed interface Screen {
    data object Loading : Screen
    data object Login : Screen
    data class Error(val msg: String) : Screen
    data class Main(val acc: Account) : Screen
}

private val TABS = listOf("Início", "Ao vivo", "Filmes", "Séries")
private data class Rail(val title: String, val kind: Kind, val items: List<Item>)

@Composable
fun AcoApp(tick: Int, play: PlayFn) {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf<Screen>(Screen.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        screen = Screen.Loading
        screen = try {
            val acc = withContext(Dispatchers.IO) {
                // Só chama o getappuser (que pode gerar teste) se o aparelho já tem lista.
                if (Panel.hasList(ctx) == false) null else Panel.loadAccount(ctx)
            }
            if (acc != null) Screen.Main(acc) else Screen.Login
        } catch (e: Exception) {
            Screen.Error(e.message ?: "Sem conexão")
        }
    }
    Backdrop {
        when (val s = screen) {
            Screen.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent)
            }
            Screen.Login -> LoginScreen { reload++ }
            is Screen.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Não foi possível conectar", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(s.msg, color = Muted)
                    GlowButton("Tentar de novo") { reload++ }
                }
            }
            is Screen.Main -> MainScreen(remember(s.acc) { Xtream(s.acc) }, s.acc, tick, play)
        }
    }
}

@Composable
fun Backdrop(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(Bg)) {
        AsyncImage(
            model = Panel.bgUrl(ctx), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.5f)
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(listOf(Accent.copy(alpha = 0.28f), Color.Transparent), center = Offset(1500f, -100f), radius = 1300f)
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg.copy(alpha = 0.25f), Bg.copy(alpha = 0.9f)))))
        content()
    }
}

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
            TopBar(wide, tab, { tab = it }, acc)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (tab) {
                    0 -> HomeTab(x, wide, tick, open, play) { tab = it }
                    1 -> BrowseTab(x, Kind.LIVE, wide, open)
                    2 -> BrowseTab(x, Kind.MOVIE, wide, open)
                    else -> BrowseTab(x, Kind.SERIES, wide, open)
                }
            }
            if (!wide) {
                Row(
                    Modifier.padding(16.dp).fillMaxWidth().glass(RoundedCornerShape(50)).padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TABS.forEachIndexed { i, t -> PillButton(t, i == tab, Modifier.weight(1f)) { tab = i } }
                }
            }
        }
    }
}

@Composable
fun TopBar(wide: Boolean, tab: Int, onTab: (Int) -> Unit, acc: Account) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = pad(wide), vertical = if (wide) 20.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = Panel.logoUrl(ctx), contentDescription = "AcoPlay", contentScale = ContentScale.Fit,
            modifier = Modifier.height(if (wide) 40.dp else 32.dp).widthIn(max = 160.dp)
        )
        Spacer(Modifier.weight(1f))
        if (wide) {
            Row(Modifier.glass(RoundedCornerShape(50)).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TABS.forEachIndexed { i, t -> PillButton(t, i == tab) { onTab(i) } }
            }
            Spacer(Modifier.weight(1f))
            Text(clockText(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        } else if (acc.expire.isNotBlank()) {
            Text("Ativo até " + acc.expire, color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun HomeTab(x: Xtream, wide: Boolean, tick: Int, open: (Item) -> Unit, play: PlayFn, goTab: (Int) -> Unit) {
    val ctx = LocalContext.current
    var banners by remember { mutableStateOf(emptyList<String>()) }
    var rails by remember { mutableStateOf<List<Rail>?>(null) }
    val history = remember(tick) { History.load(ctx) }
    LaunchedEffect(Unit) {
        banners = withContext(Dispatchers.IO) { Panel.banners(ctx) }
        rails = withContext(Dispatchers.IO) {
            listOf(Kind.MOVIE to "Filmes", Kind.SERIES to "Séries", Kind.LIVE to "Ao vivo").mapNotNull { (k, label) ->
                runCatching {
                    val c = x.categories(k).firstOrNull()
                    if (c == null) null else Rail("$label · ${c.name}", k, x.items(k, c.id).take(30))
                }.getOrNull()
            }
        }
    }
    val featured = rails?.firstOrNull { it.kind == Kind.MOVIE }?.items?.firstOrNull()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (wide) 22.dp else 18.dp)
    ) {
        item { Hero(wide, banners, featured, { featured?.let(open) }, { goTab(2) }) }
        if (history.isNotEmpty()) item {
            RailRow("Continuar assistindo", wide) {
                items(history) { h ->
                    PosterCard(h.name, h.image, wide, landscape = true, progress = h.progress) { play(h.name, h.image, h.url, true) }
                }
            }
        }
        val list = rails
        if (list == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
            }
        } else {
            list.forEach { r ->
                item {
                    RailRow(r.title, wide) {
                        items(r.items) { it2 ->
                            val live = r.kind == Kind.LIVE
                            PosterCard(it2.name, it2.image, wide, landscape = live, logo = live) { open(it2) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(wide: Boolean, banners: List<String>, featured: Item?, onPlay: () -> Unit, onMore: () -> Unit) {
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(banners) {
        idx = 0
        while (banners.size > 1) {
            delay(6000)
            idx = (idx + 1) % banners.size
        }
    }
    val banner = banners.getOrNull(idx)
    val image = banner ?: featured?.image
    val shape = RoundedCornerShape(if (wide) 32.dp else 28.dp)
    Box(
        Modifier.padding(horizontal = pad(wide)).fillMaxWidth().height(if (wide) 330.dp else 300.dp)
            .clip(shape).background(Color.White.copy(alpha = 0.06f)).border(1.dp, Color.White.copy(alpha = 0.18f), shape)
    ) {
        if (!image.isNullOrBlank()) {
            AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (banner == null) {
            Box(
                Modifier.fillMaxSize().background(
                    if (wide) Brush.horizontalGradient(listOf(Bg.copy(alpha = 0.9f), Color.Transparent))
                    else Brush.verticalGradient(listOf(Color.Transparent, Bg.copy(alpha = 0.92f)))
                )
            )
        }
        Column(
            Modifier.align(Alignment.BottomStart).padding(if (wide) 36.dp else 20.dp).widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (banner == null) {
                Chip("EM DESTAQUE")
                Text(
                    featured?.name ?: "Bem-vindo à AcoPlay", color = Color.White, fontWeight = FontWeight.ExtraBold,
                    fontSize = if (wide) 48.sp else 30.sp, lineHeight = if (wide) 50.sp else 32.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (featured != null) GlowButton("▶  Assistir", onClick = onPlay)
                GlassButton("Ver filmes", onClick = onMore)
            }
        }
    }
}

@Composable
private fun RailRow(title: String, wide: Boolean, content: LazyListScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title, color = Color.White, fontSize = if (wide) 20.sp else 17.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = pad(wide))
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = pad(wide), vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 12.dp),
            content = content
        )
    }
}

@Composable
private fun BrowseTab(x: Xtream, kind: Kind, wide: Boolean, open: (Item) -> Unit) {
    var cats by remember(kind) { mutableStateOf<List<Category>?>(null) }
    var sel by remember(kind) { mutableStateOf<Category?>(null) }
    var items by remember(kind) { mutableStateOf<List<Item>?>(null) }
    LaunchedEffect(kind) {
        val c = withContext(Dispatchers.IO) { runCatching { x.categories(kind) }.getOrDefault(emptyList()) }
        cats = c
        sel = c.firstOrNull()
    }
    LaunchedEffect(kind, sel) {
        val c = sel ?: return@LaunchedEffect
        items = null
        items = withContext(Dispatchers.IO) { runCatching { x.items(kind, c.id) }.getOrDefault(emptyList()) }
    }

    val catList = cats
    if (catList == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        return
    }
    if (catList.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Nada por aqui ainda.", color = Muted) }
        return
    }

    if (wide) {
        Row(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.width(280.dp).fillMaxHeight().padding(start = 40.dp, bottom = 20.dp)
                    .glass(RoundedCornerShape(28.dp), 0.08f),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(catList) { c ->
                    PillButton(c.name, c == sel, Modifier.fillMaxWidth()) { sel = c }
                }
            }
            ItemGrid(items, kind, true, open, Modifier.weight(1f))
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(catList) { c ->
                    PillButton(c.name, c == sel, Modifier.glass(RoundedCornerShape(50), 0.06f)) { sel = c }
                }
            }
            ItemGrid(items, kind, false, open, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ItemGrid(list: List<Item>?, kind: Kind, wide: Boolean, open: (Item) -> Unit, modifier: Modifier) {
    if (list == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        return
    }
    val live = kind == Kind.LIVE
    val cell = if (live) (if (wide) 270.dp else 205.dp) else (if (wide) 162.dp else 124.dp)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(cell),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = pad(wide), vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(list) { item ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                PosterCard(item.name, item.image, wide, landscape = live, logo = live) { open(item) }
            }
        }
    }
}

@Composable
private fun SeriesScreen(x: Xtream, s: Item, play: PlayFn) {
    var seasons by remember { mutableStateOf<Map<String, List<Episode>>?>(null) }
    var season by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(s.id) {
        val m = withContext(Dispatchers.IO) { runCatching { x.episodes(s.id) }.getOrDefault(emptyMap()) }
        seasons = m
        season = m.keys.firstOrNull()
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 700.dp
        val map = seasons
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = pad(wide), vertical = if (wide) 36.dp else 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Bottom) {
                    AsyncImage(
                        model = s.image, contentDescription = s.name, contentScale = ContentScale.Crop,
                        modifier = Modifier.size(if (wide) 170.dp else 110.dp, if (wide) 250.dp else 160.dp)
                            .clip(RoundedCornerShape(22.dp)).background(Color(0xFF143436))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("SÉRIE")
                        Text(
                            s.name, color = Color.White, fontWeight = FontWeight.ExtraBold,
                            fontSize = if (wide) 42.sp else 26.sp, lineHeight = if (wide) 44.sp else 28.sp, maxLines = 3
                        )
                        if (map != null) Text("${map.size} temporada(s)", color = Muted)
                    }
                }
            }
            if (map == null) {
                item { CircularProgressIndicator(color = Accent) }
            } else if (map.isEmpty()) {
                item { Text("Nenhum episódio encontrado.", color = Muted) }
            } else {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                        items(map.keys.toList()) { k ->
                            PillButton("Temporada $k", k == season, Modifier.glass(RoundedCornerShape(50), 0.06f)) { season = k }
                        }
                    }
                }
                items(map[season].orEmpty()) { e ->
                    FocusBox(RoundedCornerShape(22.dp), Modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), 0.08f), {
                        play("${s.name} · ${e.title}", s.image, x.episodeUrl(e), true)
                    }) { _ ->
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            AsyncImage(
                                model = e.image.ifBlank { s.image }, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(if (wide) 160.dp else 110.dp, if (wide) 90.dp else 62.dp)
                                    .clip(RoundedCornerShape(14.dp)).background(Color(0xFF143436))
                            )
                            Text(e.title, color = Color.White, fontSize = if (wide) 17.sp else 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoginScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val qr = remember { qrBitmap(Panel.qrText(ctx)).asImageBitmap() }
    val mac = remember { Panel.mac(ctx) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
        focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
        focusedLabelColor = Accent, unfocusedLabelColor = Muted, cursorColor = Accent
    )

    // Botão Prosseguir: pede ao painel (ChatBot) para gerar o teste neste MAC.
    val prosseguir: () -> Unit = {
        if (!busy) scope.launch {
            busy = true
            msg = null
            val acc = withContext(Dispatchers.IO) { runCatching { Panel.loadAccount(ctx) }.getOrNull() }
            busy = false
            if (acc != null) onDone() else msg = "Não foi possível liberar o teste agora. Fale com sua revenda."
        }
    }
    val entrar: () -> Unit = {
        if (!busy) scope.launch {
            busy = true
            msg = null
            val err = withContext(Dispatchers.IO) {
                runCatching { Panel.login(ctx, user, pass) }.getOrElse { "Sem conexão com o servidor." }
            }
            busy = false
            if (err == null) onDone() else msg = err
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val wide = maxWidth > 700.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().glass(RoundedCornerShape(36.dp), 0.08f)
                    .padding(if (wide) 40.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("Bem-vindo à AcoPlay", color = Color.White, fontSize = if (wide) 32.sp else 26.sp, fontWeight = FontWeight.ExtraBold)
                Row(
                    Modifier.fillMaxWidth().glass(RoundedCornerShape(50), 0.06f).padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PillButton("Teste grátis", tab == 0, Modifier.weight(1f)) { tab = 0; msg = null }
                    PillButton("Usuário e senha", tab == 1, Modifier.weight(1f)) { tab = 1; msg = null }
                }

                if (tab == 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            qr, contentDescription = "QR Code",
                            modifier = Modifier.size(if (wide) 150.dp else 120.dp).clip(RoundedCornerShape(20.dp)).background(Color.White)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("MAC deste aparelho", color = Muted, fontSize = 13.sp)
                            Text(mac, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("Toque em Prosseguir para liberar seu teste.", color = Muted, fontSize = 14.sp)
                        }
                    }
                    if (busy) Text("Gerando seu teste... pode levar até 1 minuto.", color = Accent, fontSize = 14.sp)
                    msg?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 14.sp) }
                    GlowButton(if (busy) "Aguarde..." else "Prosseguir", Modifier.fillMaxWidth(), onClick = prosseguir)
                } else {
                    OutlinedTextField(
                        value = user, onValueChange = { user = it }, label = { Text("Usuário") }, singleLine = true,
                        shape = RoundedCornerShape(18.dp), colors = fieldColors, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pass, onValueChange = { pass = it }, label = { Text("Senha") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(18.dp), colors = fieldColors, modifier = Modifier.fillMaxWidth()
                    )
                    msg?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 14.sp) }
                    GlowButton(if (busy) "Entrando..." else "Entrar", Modifier.fillMaxWidth(), onClick = entrar)
                }
            }
        }
    }
}
