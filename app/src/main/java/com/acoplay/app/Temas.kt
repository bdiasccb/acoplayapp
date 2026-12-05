package com.acoplay.app

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Um tema: cores do app e o desenho do fundo. */
data class Tema(
    val id: String, val nome: String,
    val accent: Color, val accent2: Color, val extra: Color,
    val bg: Color, val topo: Color, val painel: Color
)

/** Fonte gamer do app. */
val GameFont = FontFamily(Font(R.font.gamer, FontWeight.Normal), Font(R.font.gamer, FontWeight.Bold))

/** Escolhas do usuário (tema, modo de tela, ajuste do vídeo). Ficam salvas no aparelho. */
object Estilo {
    val temas = listOf(
        Tema("acoplay", "AcoPlay", Color(0xFF3BE6DC), Color(0xFF1FB3AB), Color(0xFF3D5BFF), Color(0xFF04070A), Color(0xFF07161C), Color(0xFF0E1C22)),
        Tema("gamer", "Gamer", Color(0xFFC13BFF), Color(0xFF00E5FF), Color(0xFFFF2E88), Color(0xFF07030D), Color(0xFF1A0830), Color(0xFF1B0E2E)),
        Tema("natureza", "Natureza", Color(0xFF8BE36B), Color(0xFF2FA866), Color(0xFFF2CF4A), Color(0xFF03100A), Color(0xFF0C2A16), Color(0xFF0F2818)),
        Tema("matrix", "Matrix", Color(0xFF00FF66), Color(0xFF00B347), Color(0xFF7DFFAE), Color(0xFF000400), Color(0xFF00170A), Color(0xFF021309)),
        Tema("feminino", "Feminino", Color(0xFFFF6FB5), Color(0xFFC77DFF), Color(0xFFFFC2E0), Color(0xFF13060F), Color(0xFF2E0F27), Color(0xFF2B1024)),
        Tema("futebol", "Futebol", Color(0xFF34E86F), Color(0xFFFFD43B), Color(0xFF2196F3), Color(0xFF021006), Color(0xFF07331A), Color(0xFF0A2914)),
    )
    var tema by mutableStateOf(temas[0])
    var modoTela by mutableStateOf("auto")   // auto | celular | tv
    var video by mutableStateOf("normal")    // normal | preencher | zoom
    var saiu by mutableStateOf(false)

    private fun prefs(c: Context) = c.getSharedPreferences("aco", Context.MODE_PRIVATE)

    fun carregar(c: Context) {
        val p = prefs(c)
        tema = temas.firstOrNull { it.id == p.getString("tema", "acoplay") } ?: temas[0]
        modoTela = p.getString("modo", "auto") ?: "auto"
        video = p.getString("video", "normal") ?: "normal"
        saiu = p.getBoolean("saiu", false)
    }

    private fun salvar(c: Context) {
        prefs(c).edit().putString("tema", tema.id).putString("modo", modoTela).putString("video", video)
            .putBoolean("saiu", saiu).apply()
    }

    fun mudarTema(c: Context, t: Tema) { tema = t; salvar(c) }
    fun mudarModo(c: Context, m: String) { modoTela = m; salvar(c) }
    fun mudarVideo(c: Context, v: String) { video = v; salvar(c) }

    /** Deslogar: o app volta para a tela de entrada e o painel solta a lista que entrou por usuário e senha. */
    fun sairDaConta(c: Context) {
        saiu = true
        salvar(c)
        val dev = Panel.deviceId(c)
        Thread {
            runCatching { Net.postJson(Config.PANEL + "logout_r.php", org.json.JSONObject().put("mac", dev).toString()) }
        }.start()
    }

    fun entrou(c: Context) { saiu = false; salvar(c) }

    /** Tela larga (TV) ou estreita (celular), respeitando a escolha do usuário. */
    fun wide(auto: Boolean) = when (modoTela) { "celular" -> false; "tv" -> true; else -> auto }

    @OptIn(UnstableApi::class)
    fun resize(): Int = when (video) {
        "preencher" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        "zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
}

/** Aplica a fonte gamer em todos os textos de dentro. */
@Composable
fun ComFonte(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = GameFont)) { content() }
}

/* ================= Fundos (wallpapers desenhados) ================= */

private fun DrawScope.glow(c: Color, a: Float, cx: Float, cy: Float, r: Float) {
    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), center = Offset(cx, cy), radius = r), radius = r, center = Offset(cx, cy))
}

fun DrawScope.desenhaFundo(t: Tema) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(t.topo, t.bg)))
    val rnd = Random(7)
    when (t.id) {
        "gamer" -> {
            glow(t.accent, 0.45f, w * 0.85f, h * 0.05f, w * 0.5f)
            glow(t.extra, 0.30f, w * 0.05f, h * 0.15f, w * 0.4f)
            glow(t.accent2, 0.25f, w * 0.5f, h * 0.62f, w * 0.45f)
            // chão de grade neon em perspectiva
            val hz = h * 0.62f
            drawLine(t.accent2.copy(alpha = 0.7f), Offset(0f, hz), Offset(w, hz), strokeWidth = 2.dp.toPx())
            for (i in -14..14) {
                drawLine(t.accent.copy(alpha = 0.28f), Offset(w / 2 + i * w * 0.02f, hz), Offset(w / 2 + i * w * 0.16f, h), strokeWidth = 1.5.dp.toPx())
            }
            var y = 0f
            var k = 1f
            while (hz + y < h) {
                drawLine(t.accent.copy(alpha = 0.25f), Offset(0f, hz + y), Offset(w, hz + y), strokeWidth = 1.5.dp.toPx())
                k *= 1.35f; y += 6.dp.toPx() * k
            }
            // sol retrô
            val sr = h * 0.18f
            drawCircle(Brush.verticalGradient(listOf(t.extra, t.accent), startY = hz - sr * 2, endY = hz), radius = sr, center = Offset(w * 0.5f, hz - sr * 0.35f), alpha = 0.35f)
            // círculos e cruzes de controle
            repeat(18) {
                val x = rnd.nextFloat() * w; val yy = rnd.nextFloat() * hz * 0.9f; val s = (6 + rnd.nextInt(10)).dp.toPx()
                val c = listOf(t.accent, t.accent2, t.extra)[it % 3].copy(alpha = 0.22f)
                if (it % 2 == 0) drawCircle(c, s / 2, Offset(x, yy), style = Stroke(1.5.dp.toPx()))
                else { drawLine(c, Offset(x - s / 2, yy), Offset(x + s / 2, yy), 1.5.dp.toPx()); drawLine(c, Offset(x, yy - s / 2), Offset(x, yy + s / 2), 1.5.dp.toPx()) }
            }
        }
        "natureza" -> {
            glow(t.extra, 0.30f, w * 0.85f, h * 0.0f, w * 0.45f)
            glow(t.accent, 0.20f, w * 0.1f, h * 0.9f, w * 0.5f)
            // morros
            for (i in 0..2) {
                val base = h * (0.72f + i * 0.09f)
                drawCircle(t.accent2.copy(alpha = 0.10f + i * 0.06f), w * (0.55f - i * 0.05f), Offset(w * (0.2f + i * 0.35f), base + w * 0.45f))
            }
            // folhas
            repeat(46) {
                val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h; val s = (14 + rnd.nextInt(26)).dp.toPx()
                val c = listOf(t.accent, t.accent2, Color(0xFF4CAF50))[it % 3].copy(alpha = 0.10f + rnd.nextFloat() * 0.12f)
                rotate(rnd.nextFloat() * 360f, pivot = Offset(x, y)) {
                    drawOval(c, topLeft = Offset(x - s / 2, y - s / 5), size = Size(s, s / 2.5f))
                    drawLine(t.bg.copy(alpha = 0.4f), Offset(x - s / 2, y), Offset(x + s / 2, y), 1.dp.toPx())
                }
            }
        }
        "matrix" -> {
            glow(t.accent, 0.15f, w * 0.5f, h * 0.3f, w * 0.6f)
            val chars = "アイウエオカキクケコサシスセソ0123456789ACOPLAY"
            val fs = 14.dp.toPx()
            val paint = Paint().apply { textSize = fs; typeface = Typeface.MONOSPACE; isAntiAlias = true }
            var x = fs * 0.3f
            while (x < w) {
                val len = 6 + rnd.nextInt(18)
                val start = rnd.nextFloat() * h * 1.1f - h * 0.2f
                for (j in 0 until len) {
                    val y = start + j * fs * 1.15f
                    if (y < 0 || y > h) continue
                    val head = j == len - 1
                    val a = if (head) 0.9f else (0.08f + 0.45f * j / len)
                    paint.color = (if (head) Color(0xFFCCFFDD) else t.accent).copy(alpha = a).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(chars[rnd.nextInt(chars.length)].toString(), x, y, paint)
                }
                x += fs * 1.25f
            }
        }
        "feminino" -> {
            glow(t.accent, 0.35f, w * 0.9f, h * 0.05f, w * 0.5f)
            glow(t.accent2, 0.30f, w * 0.05f, h * 0.9f, w * 0.5f)
            glow(t.extra, 0.15f, w * 0.5f, h * 0.5f, w * 0.4f)
            // bolhas de luz
            repeat(34) {
                val r = (8 + rnd.nextInt(46)).dp.toPx()
                val c = listOf(t.accent, t.accent2, t.extra)[it % 3]
                drawCircle(c.copy(alpha = 0.05f + rnd.nextFloat() * 0.10f), r, Offset(rnd.nextFloat() * w, rnd.nextFloat() * h))
            }
            // brilhos
            repeat(26) {
                val x = rnd.nextFloat() * w; val y = rnd.nextFloat() * h; val s = (3 + rnd.nextInt(6)).dp.toPx()
                val c = Color.White.copy(alpha = 0.25f + rnd.nextFloat() * 0.3f)
                drawLine(c, Offset(x - s, y), Offset(x + s, y), 1.dp.toPx(), StrokeCap.Round)
                drawLine(c, Offset(x, y - s), Offset(x, y + s), 1.dp.toPx(), StrokeCap.Round)
            }
        }
        "futebol" -> {
            // gramado listrado
            val faixas = 12
            for (i in 0 until faixas) if (i % 2 == 0)
                drawRect(Color(0xFF0E5A2A).copy(alpha = 0.35f), topLeft = Offset(w * i / faixas, 0f), size = Size(w / faixas, h))
            glow(Color.White, 0.10f, w * 0.15f, 0f, w * 0.35f)
            glow(Color.White, 0.10f, w * 0.85f, 0f, w * 0.35f)
            val lc = Color.White.copy(alpha = 0.16f)
            val st = Stroke(2.dp.toPx())
            val m = 24.dp.toPx()
            drawRect(lc, topLeft = Offset(m, m), size = Size(w - 2 * m, h - 2 * m), style = st)
            drawLine(lc, Offset(w / 2, m), Offset(w / 2, h - m), 2.dp.toPx())
            drawCircle(lc, h * 0.16f, Offset(w / 2, h / 2), style = st)
            drawCircle(lc, 4.dp.toPx(), Offset(w / 2, h / 2))
            val ah = h * 0.5f; val aw = w * 0.12f
            drawRect(lc, topLeft = Offset(m, (h - ah) / 2), size = Size(aw, ah), style = st)
            drawRect(lc, topLeft = Offset(w - m - aw, (h - ah) / 2), size = Size(aw, ah), style = st)
            glow(t.accent2, 0.10f, w * 0.5f, h * 0.5f, w * 0.3f)
        }
        else -> { // AcoPlay
            glow(t.accent, 0.30f, w * 0.88f, h * 0.02f, w * 0.55f)
            glow(Color(0xFF0E6B66), 0.45f, w * 0.10f, h * 0.05f, w * 0.38f)
            glow(t.extra, 0.20f, w * 0.05f, h * 1.0f, w * 0.50f)
            glow(t.accent2, 0.14f, w * 0.65f, h * 0.95f, w * 0.40f)
            rotate(-16f, pivot = Offset(w / 2, h / 2)) {
                for (i in 0..6) {
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, t.accent.copy(alpha = 0.045f), Color.Transparent)),
                        topLeft = Offset(-w * 0.2f, h * (0.08f + i * 0.15f)), size = Size(w * 1.4f, h * (0.012f + (i % 3) * 0.008f))
                    )
                }
            }
            val step = 36.dp.toPx()
            var y = step / 2
            while (y < h) {
                var x = step / 2
                while (x < w) { drawCircle(Color.White.copy(alpha = 0.03f), 1.1.dp.toPx(), Offset(x, y)); x += step }
                y += step
            }
        }
    }
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), center = Offset(w / 2, h / 2), radius = maxOf(w, h) * 0.75f))
}

/* ================= Engrenagem e tela de Configurações ================= */

@Composable
fun GearIcon(color: Color = Color.White, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val c = Offset(s / 2, s / 2)
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val p1 = Offset(c.x + cos(a).toFloat() * s * 0.30f, c.y + sin(a).toFloat() * s * 0.30f)
            val p2 = Offset(c.x + cos(a).toFloat() * s * 0.46f, c.y + sin(a).toFloat() * s * 0.46f)
            drawLine(color, p1, p2, strokeWidth = s * 0.16f, cap = StrokeCap.Butt)
        }
        drawCircle(color, s * 0.31f, c)
        drawCircle(Bg, s * 0.12f, c)
    }
}

@Composable
private fun Secao(titulo: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().panel(RoundedCornerShape(22.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(titulo, color = Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun Ajustes(acc: Account, wide: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pad(wide), vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GearIcon(Accent, 26.dp)
            Text("Configurações", color = Color.White, fontSize = if (wide) 28.sp else 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassButton("Voltar", onClick = onClose)
        }

        Secao("Tema") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Estilo.temas.forEach { t ->
                    val sel = t.id == Estilo.tema.id
                    FocusBox(RoundedCornerShape(18.dp), Modifier.width(if (wide) 170.dp else 140.dp), { Estilo.mudarTema(ctx, t) }) { _ ->
                        Column {
                            Box(Modifier.fillMaxWidth().height(if (wide) 86.dp else 70.dp).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))) {
                                Canvas(Modifier.fillMaxSize()) { desenhaFundo(t) }
                                Row(Modifier.align(Alignment.BottomStart).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    listOf(t.accent, t.accent2, t.extra).forEach { c -> Box(Modifier.size(14.dp).clip(RoundedCornerShape(50)).background(c)) }
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().background(if (sel) t.accent else t.painel).padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(t.nome, color = if (sel) t.bg else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                if (sel) Text("✓", color = t.bg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        Secao("Modo de tela") {
            Text("Escolha onde o app está sendo usado. Muda a arrumação das telas.", color = Muted, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("auto" to "Automático", "celular" to "Celular", "tv" to "TV ou TV Box").forEach { (k, n) ->
                    PillButton(n, Estilo.modoTela == k, Modifier.panel(RoundedCornerShape(50))) { Estilo.mudarModo(ctx, k) }
                }
            }
        }

        Secao("Ajuste do vídeo") {
            Text("Se algum canal não ocupa a tela toda, use Tela cheia ou Zoom.", color = Muted, fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("normal" to "Normal", "preencher" to "Tela cheia (esticar)", "zoom" to "Zoom (corta as bordas)").forEach { (k, n) ->
                    PillButton(n, Estilo.video == k, Modifier.panel(RoundedCornerShape(50))) { Estilo.mudarVideo(ctx, k) }
                }
            }
        }

        Secao("Conta") {
            Text("Usuário: ${acc.user}", color = Color.White, fontSize = 15.sp)
            if (acc.expire.isNotBlank()) Text("Válido até: ${acc.expire.split("-").reversed().joinToString("/")}", color = Muted, fontSize = 14.sp)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.widthIn(max = 320.dp)) {
                GlowButton("Sair da conta (deslogar)", Modifier.fillMaxWidth()) { Estilo.sairDaConta(ctx) }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}
