package dev.coletor.vibra.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Os módulos do menu principal. */
enum class Modulo(val rotulo: String) {
    ROTA("ROTA"),
    FORA_DE_ROTA("FORA DE ROTA"),
    SENSORES("SENSORES"),
    CONFORMIDADE("CONFORMIDADE"),
    CONFIGURACAO("CONFIGURAÇÃO"),
}

@Composable
fun MenuPrincipal(nomeDaFonte: String, aoAbrir: (Modulo) -> Unit) {
    var sobre by remember { mutableStateOf(false) }
    TelaColetor(
        titulo = "Menu principal",
        teclas = {
            Tecla("Sobre") { sobre = true }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Modulo.entries.chunked(3).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    linha.forEach { m -> Bloco(m, Modifier.weight(1f)) { aoAbrir(m) } }
                    repeat(3 - linha.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (sobre) {
        AlertDialog(
            onDismissRequest = { sobre = false },
            confirmButton = { TextButton(onClick = { sobre = false }) { Text("Fechar") } },
            title = { Text("Fluxo Coletor 0.5") },
            text = {
                Text(
                    "Coletor de vibração do Fluxo Vibro.\n\nSensor ativo: $nomeDaFonte\n\n" +
                        "Módulos: Rota, Fora de rota, Sensores, Conformidade (ISO 10816-3) e Configuração.",
                )
            },
        )
    }
}

@Composable
private fun Bloco(m: Modulo, modifier: Modifier, aoTocar: () -> Unit) {
    Column(
        modifier
            .aspectRatio(0.85f)
            .background(Cores.painel, RoundedCornerShape(10.dp))
            .border(1.dp, Cores.barra, RoundedCornerShape(10.dp))
            .clickable(onClick = aoTocar)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(56.dp)) { desenharIcone(m) }
        Text(
            m.rotulo,
            color = Cores.texto,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
}

/** Ícones próprios, desenhados em linha simples. */
private fun DrawScope.desenharIcone(m: Modulo) {
    val w = size.width
    val h = size.height
    val traco = Stroke(width = w * 0.06f, cap = StrokeCap.Round)
    val cor = Cores.destaque
    when (m) {
        Modulo.ROTA -> {
            // Caminho com pontos de parada.
            val p = Path().apply {
                moveTo(w * 0.15f, h * 0.85f)
                cubicTo(w * 0.15f, h * 0.45f, w * 0.85f, h * 0.6f, w * 0.85f, h * 0.15f)
            }
            drawPath(p, cor, style = traco)
            listOf(Offset(w * 0.15f, h * 0.85f), Offset(w * 0.5f, h * 0.55f), Offset(w * 0.85f, h * 0.15f))
                .forEach { drawCircle(cor, w * 0.08f, it) }
        }
        Modulo.FORA_DE_ROTA -> {
            // Forma de onda.
            val p = Path()
            for (i in 0..40) {
                val x = w * i / 40f
                val y = h * 0.5f - h * 0.3f * sin(i / 40.0 * 6 * PI).toFloat() * (1 - i / 60f)
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            drawPath(p, cor, style = traco)
        }
        Modulo.SENSORES -> {
            // Sensor com ondas de rádio.
            drawCircle(cor, w * 0.1f, Offset(w * 0.5f, h * 0.7f))
            listOf(0.25f, 0.42f).forEach { r ->
                drawArc(
                    cor, 225f, 90f, false,
                    topLeft = Offset(w * (0.5f - r), h * (0.7f - r)),
                    size = androidx.compose.ui.geometry.Size(w * 2 * r, h * 2 * r),
                    style = traco,
                )
            }
        }
        Modulo.CONFORMIDADE -> {
            // Mostrador com ponteiro.
            drawArc(
                cor, 180f, 180f, false,
                topLeft = Offset(w * 0.1f, h * 0.2f),
                size = androidx.compose.ui.geometry.Size(w * 0.8f, h * 0.8f),
                style = traco,
            )
            val ang = 225.0 * PI / 180
            drawLine(
                cor, Offset(w * 0.5f, h * 0.6f),
                Offset(w * 0.5f + w * 0.3f * cos(ang).toFloat() * -1, h * 0.6f + h * 0.3f * sin(ang).toFloat()),
                strokeWidth = w * 0.06f, cap = StrokeCap.Round,
            )
        }
        Modulo.CONFIGURACAO -> {
            // Engrenagem simplificada.
            val c = Offset(w * 0.5f, h * 0.5f)
            for (i in 0 until 8) {
                val a = i * PI / 4
                drawLine(
                    cor,
                    Offset(c.x + w * 0.25f * cos(a).toFloat(), c.y + h * 0.25f * sin(a).toFloat()),
                    Offset(c.x + w * 0.42f * cos(a).toFloat(), c.y + h * 0.42f * sin(a).toFloat()),
                    strokeWidth = w * 0.1f, cap = StrokeCap.Round,
                )
            }
            drawCircle(cor, w * 0.27f, c, style = traco)
            drawCircle(cor, w * 0.08f, c)
        }
    }
}
