package com.acoplay.app

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Accent: Color get() = Estilo.tema.accent
val Bg: Color get() = Estilo.tema.bg
val Muted = Color.White.copy(alpha = 0.72f)

fun pad(wide: Boolean): Dp = if (wide) 40.dp else 18.dp

fun Modifier.glass(shape: Shape = RoundedCornerShape(28.dp), alpha: Float = 0.10f): Modifier =
    this.clip(shape)
        .background(Color.White.copy(alpha = alpha))
        .border(1.dp, Color.White.copy(alpha = 0.18f), shape)

@Composable
fun FocusBox(
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable BoxScope.(Boolean) -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, label = "scale")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(if (focused) 22.dp else 0.dp, shape, ambientColor = Accent, spotColor = Accent)
            .clip(shape)
            .then(if (focused) Modifier.border(3.dp, Color.White, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
    ) { content(focused) }
}

@Composable
fun GlowButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (f) 1.06f else 1f, label = "btn")
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(if (f) 20.dp else 6.dp, shape, ambientColor = Accent, spotColor = Accent)
            .clip(shape)
            .background(Color.White)
            .then(if (f) Modifier.border(3.dp, Accent, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Bg, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
fun GlassButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .glass(shape, if (f) 0.30f else 0.12f)
            .then(if (f) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Composable
fun PillButton(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val f by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(50)
    val bg = when {
        selected -> Color.White
        f -> Color.White.copy(alpha = 0.25f)
        else -> Color.Transparent
    }
    Box(
        modifier
            .clip(shape)
            .background(bg)
            .then(if (f) Modifier.border(2.dp, if (selected) Accent else Color.White, shape) else Modifier)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (selected) Bg else Color.White, fontSize = 15.sp, maxLines = 1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun Chip(text: String) {
    Text(
        text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.glass(RoundedCornerShape(50), 0.16f).padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
fun PosterCard(
    title: String,
    image: String,
    wide: Boolean,
    landscape: Boolean = false,
    logo: Boolean = false,
    progress: Float = -1f,
    onClick: () -> Unit
) {
    val w = if (landscape) (if (wide) 260.dp else 200.dp) else (if (wide) 150.dp else 116.dp)
    val h = if (landscape) (if (wide) 146.dp else 112.dp) else (if (wide) 222.dp else 172.dp)
    Column(Modifier.width(w), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FocusBox(RoundedCornerShape(20.dp), Modifier.size(w, h), onClick) { _ ->
            Box(Modifier.fillMaxSize().background(Color(0xFF143436)))
            if (image.isNotBlank()) {
                AsyncImage(
                    model = image, contentDescription = title,
                    contentScale = if (logo) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (logo) 22.dp else 0.dp)
                )
            }
            Box(
                Modifier.fillMaxWidth().fillMaxHeight(0.55f).align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Bg.copy(alpha = 0.9f))))
            )
            Text(
                title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (wide) 14.sp else 12.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
            )
        }
        if (progress >= 0f) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f))) {
                Box(Modifier.fillMaxWidth(progress).height(4.dp).clip(RoundedCornerShape(50)).background(Accent))
            }
        }
    }
}

@Composable
fun clockText(): String {
    var t by remember { mutableStateOf(nowText()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            t = nowText()
        }
    }
    return t
}

private fun nowText() = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

fun qrBitmap(text: String, size: Int = 480): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) for (y in 0 until size) {
        bmp.setPixel(x, y, if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
    }
    return bmp
}
