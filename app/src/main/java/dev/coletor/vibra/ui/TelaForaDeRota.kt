package dev.coletor.vibra.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
import dev.coletor.vibra.sensor.Eixo
import dev.coletor.vibra.sensor.FonteDeVibracao
import dev.coletor.vibra.sensor.FormaDeOnda
import dev.coletor.vibra.sinal.Analise
import kotlinx.coroutines.launch

/** Medição livre, como o analisador de um coletor: escolhe eixo e amostras, mede e mostra. */
@Composable
fun TelaForaDeRota(fonte: FonteDeVibracao, ajustes: Ajustes, voltar: () -> Unit) {
    var medindo by remember { mutableStateOf(false) }
    var resultado by remember { mutableStateOf<Pair<FormaDeOnda, Analise>?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    val escopo = rememberCoroutineScope()

    TelaColetor(
        titulo = "Fora de rota",
        teclas = {
            Tecla("Voltar", aoTocar = voltar)
            Tecla(if (medindo) "Medindo…" else "Medir", habilitada = !medindo) {
                medindo = true
                erro = null
                escopo.launch {
                    try {
                        resultado = medir(fonte, ajustes)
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
            Text(fonte.nome, color = Cores.textoFraco)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Eixo.entries.forEach { e ->
                    FilterChip(selected = ajustes.eixo == e, onClick = { ajustes.eixo = e }, label = { Text("Eixo ${e.name}") })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1024, 2048, 4096).forEach { n ->
                    FilterChip(selected = ajustes.amostras == n, onClick = { ajustes.amostras = n }, label = { Text("$n") })
                }
            }
            erro?.let { Text("Erro: $it", color = Cores.perigo) }
            resultado?.let { (o, a) ->
                Resultados(o, a)
                Text("Forma de onda (g)", color = Cores.textoFraco)
                Grafico(o.amostras, Cores.onda)
                Text("Espectro (g pico), 0 a %.0f Hz".format(PT_BR, o.taxa / 2), color = Cores.textoFraco)
                Grafico(a.amplitudes, Cores.espectro, comecaEmZero = true)
            }
        }
    }
}
