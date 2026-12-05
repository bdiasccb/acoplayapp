package com.acoplay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.delay
import org.json.JSONArray
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

val Accent2 = Color(0xFF1FB3AB)
val Blue = Color(0xFF3D5BFF)

/** Gradiente da marca (botões e aba escolhida). */
val BrandBrush = Brush.horizontalGradient(listOf(Accent, Accent2))

/** Painel de vidro escuro (listas, cartões). */
fun Modifier.panel(shape: Shape = RoundedCornerShape(24.dp)): Modifier =
    this.clip(shape)
        .background(Brush.verticalGradient(listOf(Color(0xFF0E1C22).copy(alpha = 0.82f), Color(0xFF071014).copy(alpha = 0.88f))))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))), shape)

/** Fundo do app: escuro com brilhos verde-água/azul, faixas de luz e pontinhos. A revenda pode ter fundo próprio por cima. */
@Composable
fun AuroraBackground(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().background(Color(0xFF020609))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF07161C), Color(0xFF020507))))
            fun glow(c: Color, a: Float, cx: Float, cy: Float, r: Float) {
                drawCircle(
                    Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), center = Offset(cx, cy), radius = r),
                    radius = r, center = Offset(cx, cy)
                )
            }
            glow(Accent, 0.30f, w * 0.88f, h * 0.02f, w * 0.55f)
            glow(Color(0xFF0E6B66), 0.45f, w * 0.10f, h * 0.05f, w * 0.38f)
            glow(Blue, 0.20f, w * 0.05f, h * 1.0f, w * 0.50f)
            glow(Accent2, 0.14f, w * 0.65f, h * 0.95f, w * 0.40f)
            rotate(-16f, pivot = Offset(w / 2, h / 2)) {
                for (i in 0..6) {
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, Accent.copy(alpha = 0.045f), Color.Transparent)),
                        topLeft = Offset(-w * 0.2f, h * (0.08f + i * 0.15f)),
                        size = Size(w * 1.4f, h * (0.012f + (i % 3) * 0.008f))
                    )
                }
            }
            val step = 36.dp.toPx()
            val dot = 1.1.dp.toPx()
            var y = step / 2
            while (y < h) {
                var x = step / 2
                while (x < w) {
                    drawCircle(Color.White.copy(alpha = 0.03f), dot, Offset(x, y))
                    x += step
                }
                y += step
            }
            drawRect(
                Brush.radialGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)),
                    center = Offset(w / 2, h / 2), radius = maxOf(w, h) * 0.75f
                )
            )
        }
        AsyncImage(
            model = Panel.bgUrl(ctx) + "&custom=1", contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().alpha(0.30f)
        )
        content()
    }
}

/** Logo: a da revenda se tiver; senão a logo da AcoPlay do painel. */
@Composable
fun BrandLogo(modifier: Modifier) {
    val ctx = LocalContext.current
    val padrao = rememberAsyncImagePainter(Config.PANEL.removeSuffix("api/") + "img/acoplay-logo.png")
    AsyncImage(
        model = Panel.logoUrl(ctx) + "&custom=1", contentDescription = "AcoPlay",
        placeholder = padrao, error = padrao, fallback = padrao,
        contentScale = ContentScale.Fit, modifier = modifier
    )
}

/** Ícone de lupa desenhado (sem precisar de imagem). */
@Composable
fun SearchIcon(color: Color = Color.White, size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val st = s * 0.13f
        drawCircle(color, radius = s * 0.30f, center = Offset(s * 0.42f, s * 0.42f), style = Stroke(st))
        drawLine(color, Offset(s * 0.65f, s * 0.65f), Offset(s * 0.92f, s * 0.92f), strokeWidth = st, cap = StrokeCap.Round)
    }
}

/** Botão redondo pequeno (lupa etc.). */
@Composable
fun IconBtn(active: Boolean = false, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val on = f || active
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(50))
            .background(if (on) Accent else Color.White.copy(alpha = 0.10f))
            .then(if (f) Modifier.border(2.dp, Color.White, RoundedCornerShape(50)) else Modifier)
            .clickable(interactionSource = src, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content(if (on) Bg else Color.White) }
}

/** Campo de pesquisa (abre o teclado sozinho). */
@Composable
fun SearchField(q: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { fr.requestFocus() }
    }
    OutlinedTextField(
        value = q, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint, color = Muted) },
        leadingIcon = { SearchIcon(Accent) },
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedBorderColor = Accent, unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
            cursorColor = Accent, focusedContainerColor = Color.Black.copy(alpha = 0.35f),
            unfocusedContainerColor = Color.Black.copy(alpha = 0.25f)
        ),
        modifier = modifier.focusRequester(fr)
    )
}

/** Capa da grade (preenche a coluna). Filme/série em pé; canal deitado. */
@Composable
fun GridCard(title: String, image: String, live: Boolean, onClick: () -> Unit) {
    FocusBox(RoundedCornerShape(14.dp), Modifier.fillMaxWidth().aspectRatio(if (live) 16f / 9f else 2f / 3f), onClick) { _ ->
        Box(Modifier.fillMaxSize().background(Color(0xFF12262B)))
        if (image.isNotBlank()) {
            AsyncImage(
                model = image, contentDescription = title,
                contentScale = if (live) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().padding(if (live) 16.dp else 0.dp)
            )
        }
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.45f).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Bg.copy(alpha = 0.92f))))
        )
        Text(
            title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 14.sp,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}

/** Texto sem acento e em minúsculas, para comparar na pesquisa. */
fun normTxt(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

private object SearchCache {
    val map = HashMap<Kind, List<Item>>()
}

/** Pesquisa em todo o conteúdo de um tipo (baixa a lista uma vez e guarda). */
fun searchAll(acc: Account, kind: Kind, q: String): List<Item> {
    val n = normTxt(q)
    if (n.length < 2) return emptyList()
    val list = synchronized(SearchCache) {
        SearchCache.map.getOrPut(kind) {
            val action = when (kind) {
                Kind.LIVE -> "get_live_streams"
                Kind.MOVIE -> "get_vod_streams"
                Kind.SERIES -> "get_series"
            }
            val u = URLEncoder.encode(acc.user, "UTF-8")
            val p = URLEncoder.encode(acc.pass, "UTF-8")
            val arr = JSONArray(Net.get("${acc.host}/player_api.php?username=$u&password=$p&action=$action"))
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                when (kind) {
                    Kind.LIVE -> Item(o.optString("stream_id"), o.optString("name"), o.optString("stream_icon"), kind,
                        "ts", o.optInt("num"), o.optString("category_id"))
                    Kind.MOVIE -> Item(o.optString("stream_id"), o.optString("name"), o.optString("stream_icon"), kind,
                        o.optString("container_extension").ifBlank { "mp4" }, 0, o.optString("category_id"))
                    Kind.SERIES -> Item(o.optString("series_id"), o.optString("name"), o.optString("cover"), kind,
                        "ts", 0, o.optString("category_id"))
                }
            }
        }
    }
    return list.filter { normTxt(it.name).contains(n) }.take(200)
}
