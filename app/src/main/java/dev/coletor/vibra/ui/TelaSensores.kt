package dev.coletor.vibra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.coletor.vibra.sensor.FonteDeVibracao
import dev.coletor.vibra.sensor.QuickCollect
import dev.coletor.vibra.sensor.SensorSimulado

/**
 * Sensores: escolhe qual sensor o coletor usa e ajusta o sensor simulado. Aqui entram depois a busca
 * Bluetooth, a bateria e o sinal de cada sensor, e o cadastro de qual sensor fica em qual máquina.
 */
@Composable
fun TelaSensores(
    fontes: List<FonteDeVibracao>,
    ativa: FonteDeVibracao,
    aoEscolher: (FonteDeVibracao) -> Unit,
    voltar: () -> Unit,
) {
    val qc = fontes.filterIsInstance<QuickCollect>().firstOrNull()
    var abrirQc by remember { mutableStateOf(false) }
    if (qc != null && abrirQc) {
        TelaQuickCollect(qc.cliente) { abrirQc = false }
        return
    }
    TelaColetor(titulo = "Sensores", teclas = { Tecla("Voltar", aoTocar = voltar) }) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Sensor em uso (toque para trocar)", color = Cores.destaque, fontWeight = FontWeight.Bold)
            fontes.forEach { f ->
                val escolhida = f === ativa
                Row(
                    Modifier.fillMaxWidth().background(if (escolhida) Cores.barra else Cores.painel)
                        .clickable { aoEscolher(f) }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(12.dp).background(if (escolhida) Cores.normal else Cores.textoFraco, CircleShape))
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(if (f is SensorSimulado) "Sensor simulado" else f.nome, fontWeight = FontWeight.SemiBold)
                        Text(
                            when (f) {
                                is SensorSimulado -> "Sinal sintético para testar rota e alarmes"
                                is QuickCollect -> if (f.cliente.conectado.collectAsState().value) "Bluetooth · conectado"
                                else "Bluetooth · não conectado (conecte abaixo)"
                                else -> "Interno · até %.0f Hz · só para desenvolver".format(PT_BR, f.taxaMaxima)
                            },
                            color = Cores.textoFraco,
                        )
                    }
                }
                if (f is SensorSimulado && escolhida) AjusteDoSimulado(f)
            }
            Text("Bluetooth", color = Cores.destaque, fontWeight = FontWeight.Bold)
            if (qc != null) {
                Text("Procurar, conectar e testar o SKF QuickCollect CMDT 391.", color = Cores.textoFraco)
                Button(onClick = { abrirQc = true }, modifier = Modifier.fillMaxWidth()) { Text("SKF QuickCollect (Bluetooth)") }
            }
        }
    }
}

@Composable
private fun AjusteDoSimulado(s: SensorSimulado) {
    var vel by remember { mutableFloatStateOf(s.velocidadeRms.toFloat()) }
    var freq by remember { mutableFloatStateOf(s.frequencia.toFloat()) }
    Column(Modifier.fillMaxWidth().background(Cores.painel).padding(14.dp)) {
        Text("Velocidade: %.1f mm/s RMS".format(PT_BR, vel))
        Slider(value = vel, onValueChange = { vel = it; s.velocidadeRms = it.toDouble() }, valueRange = 0.2f..12f)
        Text("Frequência: %.1f Hz (%.0f rpm)".format(PT_BR, freq, freq * 60))
        Slider(value = freq, onValueChange = { freq = it; s.frequencia = it.toDouble() }, valueRange = 10f..400f)
        Text("Alerta típico 4,5 mm/s · perigo 7,1 mm/s", color = Cores.textoFraco)
    }
}
