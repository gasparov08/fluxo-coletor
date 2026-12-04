package dev.coletor.vibra.ui

import android.content.SharedPreferences
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coletor.vibra.coleta.Estado
import dev.coletor.vibra.sensor.Eixo
import dev.coletor.vibra.sensor.FonteDeVibracao
import dev.coletor.vibra.sensor.FormaDeOnda
import dev.coletor.vibra.sinal.Analise
import dev.coletor.vibra.sinal.analisar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val PT_BR: Locale = Locale.forLanguageTag("pt-BR")

/** Cores próprias do coletor: fundo grafite, destaque âmbar industrial. */
object Cores {
    val fundo = Color(0xFF15171A)
    val painel = Color(0xFF1F2328)
    val barra = Color(0xFF2B3138)
    val destaque = Color(0xFFFFB300)
    val texto = Color(0xFFE8EAED)
    val textoFraco = Color(0xFF9AA0A6)
    val onda = Color(0xFF4FC3F7)
    val espectro = Color(0xFFFFB74D)
    val normal = Color(0xFF43A047)
    val alerta = Color(0xFFFDD835)
    val perigo = Color(0xFFE53935)
}

fun corDoEstado(e: Estado): Color = when (e) {
    Estado.NAO_MEDIDO -> Cores.textoFraco
    Estado.NORMAL -> Cores.normal
    Estado.ALERTA -> Cores.alerta
    Estado.PERIGO -> Cores.perigo
}

/** Ajustes do coletor, compartilhados entre os módulos e guardados no celular. */
class Ajustes(private val prefs: SharedPreferences? = null) {
    var amostras by mutableIntStateOf(prefs?.getInt("amostras", 2048) ?: 2048)
    var eixo by mutableStateOf(Eixo.Z)
    private var operadorEstado by mutableStateOf(prefs?.getString("operador", "") ?: "")
    var operador: String
        get() = operadorEstado
        set(v) { operadorEstado = v; prefs?.edit()?.putString("operador", v)?.apply() }

    /** Último Fluxo Vibro que respondeu. Vazio = procurar sozinho (cabo USB ou rede Wi-Fi). */
    private var servidorEstado by mutableStateOf(prefs?.getString("servidor", "") ?: "")
    var servidor: String
        get() = servidorEstado
        set(v) { servidorEstado = v.trim(); prefs?.edit()?.putString("servidor", v.trim())?.apply() }

    private var tokenEstado by mutableStateOf(prefs?.getString("token", "") ?: "")
    var token: String
        get() = tokenEstado
        set(v) { tokenEstado = v; prefs?.edit()?.putString("token", v)?.apply() }
}

/** Uma medição completa: captura + análise fora da thread da tela. */
suspend fun medir(fonte: FonteDeVibracao, ajustes: Ajustes): Pair<FormaDeOnda, Analise> {
    val o = fonte.capturar(ajustes.amostras, ajustes.eixo)
    val a = withContext(Dispatchers.Default) { analisar(o.amostras, o.taxa) }
    return o to a
}

@Composable
fun TemaColetor(conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cores.destaque,
            onPrimary = Color.Black,
            background = Cores.fundo,
            surface = Cores.fundo,
            onSurface = Cores.texto,
        ),
    ) { Surface(Modifier.fillMaxSize(), color = Cores.fundo) { conteudo() } }
}

/**
 * Moldura de toda tela do coletor: barra de título com a hora em cima, conteúdo no meio e a
 * fileira de teclas de função embaixo (como num coletor portátil).
 */
@Composable
fun TelaColetor(
    titulo: String,
    teclas: @Composable RowScope.() -> Unit,
    conteudo: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        BarraDeTitulo(titulo)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) { conteudo() }
        Row(
            Modifier.fillMaxWidth().background(Cores.barra).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = teclas,
        )
    }
}

@Composable
private fun BarraDeTitulo(titulo: String) {
    var agora by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            agora = Date()
            delay(10_000)
        }
    }
    Row(
        Modifier.fillMaxWidth().background(Cores.barra).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titulo, color = Cores.texto, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text(SimpleDateFormat("HH:mm", PT_BR).format(agora), color = Cores.destaque)
    }
}

/** Tecla de função da fileira de baixo. */
@Composable
fun RowScope.Tecla(texto: String, habilitada: Boolean = true, aoTocar: () -> Unit) {
    OutlinedButton(
        onClick = aoTocar,
        enabled = habilitada,
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
    ) {
        Text(texto, maxLines = 1, fontSize = 14.sp)
    }
}

@Composable
fun Resultados(o: FormaDeOnda, a: Analise) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Taxa efetiva: %.1f Hz · %.2f s".format(PT_BR, o.taxa, o.amostras.size / o.taxa))
        Text("Aceleração RMS: %.4f g".format(PT_BR, a.aceleracaoRms))
        Text(
            "Velocidade RMS (%.0f a %.0f Hz): %.2f mm/s".format(
                PT_BR, a.faixaVelocidade.start, a.faixaVelocidade.endInclusive, a.velocidadeRms,
            ),
            fontWeight = FontWeight.Bold,
        )
        Text("Maior pico: %.1f Hz".format(PT_BR, a.picoFrequencia))
    }
}

/** Gráfico de linha simples, escalado para caber na altura. */
@Composable
fun Grafico(valores: DoubleArray, cor: Color, comecaEmZero: Boolean = false) {
    Canvas(Modifier.fillMaxWidth().height(150.dp).background(Cores.painel)) {
        if (valores.size < 2) return@Canvas
        val min = if (comecaEmZero) 0.0 else valores.min()
        val max = valores.max()
        val faixa = (max - min).takeIf { it > 0 } ?: 1.0
        val passoX = size.width / (valores.size - 1)
        val caminho = Path()
        valores.forEachIndexed { i, v ->
            val p = Offset(i * passoX, (size.height * (1 - (v - min) / faixa)).toFloat())
            if (i == 0) caminho.moveTo(p.x, p.y) else caminho.lineTo(p.x, p.y)
        }
        drawPath(caminho, cor, style = Stroke(width = 2f))
    }
}
