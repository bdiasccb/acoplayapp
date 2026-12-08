package com.acoplay.financas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

private fun brl(v: Double): String = NumberFormat.getCurrencyInstance(Locale("pt", "BR")).format(v)

@Composable
fun Revendas() {
    val ctx = LocalContext.current
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var erro by remember { mutableStateOf(false) }
    var atualizar by remember { mutableIntStateOf(0) }
    LaunchedEffect(atualizar) {
        while (true) {
            try { d = withContext(Dispatchers.IO) { Rede.get(ctx) }; erro = false } catch (_: Exception) { erro = true }
            delay(60_000)
        }
    }
    val j = d
    Column(Modifier.fillMaxSize().background(Fundo).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔁 Revendas", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            TextButton({ atualizar++ }) { Text("↻") }
        }
        if (j == null) {
            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                if (erro) Text("Sem conexão", color = Muted) else CircularProgressIndicator()
            }
            return@Column
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF15803D), Color(0xFF0E7490)))).padding(20.dp)) {
            Text("Lucro das revendas no mês", color = Color.White.copy(0.85f))
            Text(brl(j.optDouble("revendas_lucro")), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Row { Text("Recebido ${brl(j.optDouble("revendas_recebido"))}", color = Color.White, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text("Gasto ${brl(j.optDouble("revendas_gasto"))}", color = Color.White) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Mini("Recargas", j.optInt("revendas_qtd").toString(), Color(0xFF34D399), Modifier.weight(1f))
            Mini("Créditos vendidos", j.optInt("revendas_creditos").toString(), Color(0xFF38BDF8), Modifier.weight(1f))
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("ℹ️ Como funciona", color = Color.White, fontWeight = FontWeight.Bold)
            Text("As recargas são compras que os revendedores fazem na Loja do painel, pagas por PIX. O painel credita sozinho; aqui você vê quanto entrou, quanto custou em créditos e o seu lucro.", color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Mini(titulo: String, valor: String, cor: Color, m: Modifier) {
    Column(m.clip(RoundedCornerShape(18.dp)).background(Card).padding(16.dp)) {
        Text(titulo, color = Muted, fontSize = 13.sp)
        Text(valor, color = cor, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
    }
}
