package com.acoplay.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter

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
        // Fundo próprio da revenda (só aparece se ela cadastrou um)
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
