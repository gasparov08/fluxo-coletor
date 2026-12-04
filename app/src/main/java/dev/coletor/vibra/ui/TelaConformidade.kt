package dev.coletor.vibra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.coletor.vibra.coleta.ClasseMaquina
import dev.coletor.vibra.coleta.Zona
import dev.coletor.vibra.coleta.classificar
import dev.coletor.vibra.sensor.FonteDeVibracao
import kotlinx.coroutines.launch

/** Verificação de conformidade: mede e classifica a velocidade RMS nas zonas A a D. */
@Composable
fun TelaConformidade(fonte: FonteDeVibracao, ajustes: Ajustes, voltar: () -> Unit) {
    var classe by remember { mutableStateOf(ClasseMaquina.GRUPO2_RIGIDA) }
    var velocidade by remember { mutableStateOf<Double?>(null) }
    var faixa by remember { mutableStateOf("") }
    var medindo by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    val escopo = rememberCoroutineScope()

    TelaColetor(
        titulo = "Conformidade",
        teclas = {
            Tecla("Voltar", aoTocar = voltar)
            Tecla(if (medindo) "Medindo…" else "Medir", habilitada = !medindo) {
                medindo = true
                erro = null
                escopo.launch {
                    try {
                        val (_, a) = medir(fonte, ajustes)
                        velocidade = a.velocidadeRms
                        faixa = "%.0f a %.0f Hz".format(PT_BR, a.faixaVelocidade.start, a.faixaVelocidade.endInclusive)
                    } catch (t: Throwable) {
                        erro = t.message ?: t.toString()
                    } finally {
                        medindo = false
                    }
                }
            }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Referência: zonas da ISO 10816-3 (velocidade RMS de 10 a 1000 Hz)", color = Cores.textoFraco)
            ClasseMaquina.entries.forEach { c ->
                FilterChip(selected = classe == c, onClick = { classe = c }, label = { Text(c.rotulo) })
            }
            erro?.let { Text("Erro: $it", color = Cores.perigo) }
            velocidade?.let { v ->
                val zona = classificar(v, classe)
                Column(
                    Modifier.fillMaxWidth().background(corDaZona(zona)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("Zona ${zona.name}", color = Color.Black, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(zona.descricao, color = Color.Black)
                    Text("%.2f mm/s RMS ($faixa)".format(PT_BR, v), color = Color.Black)
                }
                Text(
                    "Limites desta classe: A/B %.1f · B/C %.1f · C/D %.1f mm/s".format(
                        PT_BR, classe.limiteAB, classe.limiteBC, classe.limiteCD,
                    ),
                    color = Cores.textoFraco,
                )
                if (faixa.isNotEmpty() && !faixa.endsWith("1000 Hz")) {
                    Text(
                        "Atenção: este sensor não chega a 1000 Hz, então o valor não serve para a norma.",
                        color = Cores.alerta,
                    )
                }
            }
        }
    }
}

private fun corDaZona(z: Zona): Color = when (z) {
    Zona.A -> Color(0xFF66BB6A)
    Zona.B -> Color(0xFFD4E157)
    Zona.C -> Color(0xFFFFB300)
    Zona.D -> Color(0xFFEF5350)
}
