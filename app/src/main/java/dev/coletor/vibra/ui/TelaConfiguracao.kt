package dev.coletor.vibra.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.coletor.vibra.sensor.Eixo

/** Ajustes do coletor. Operador, servidor e senha ficam guardados no celular. */
@Composable
fun TelaConfiguracao(ajustes: Ajustes, voltar: () -> Unit) {
    TelaColetor(titulo = "Configuração", teclas = { Tecla("Voltar", aoTocar = voltar) }) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Medição", color = Cores.destaque, fontWeight = FontWeight.Bold)
            Text("Amostras por medição", color = Cores.textoFraco)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1024, 2048, 4096).forEach { n ->
                    FilterChip(selected = ajustes.amostras == n, onClick = { ajustes.amostras = n }, label = { Text("$n") })
                }
            }
            Text("Eixo do acelerômetro do celular", color = Cores.textoFraco)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Eixo.entries.forEach { e ->
                    FilterChip(selected = ajustes.eixo == e, onClick = { ajustes.eixo = e }, label = { Text(e.name) })
                }
            }
            Text("Unidades: métrico (g, mm/s, Hz)", color = Cores.textoFraco)

            Text("Coleta", color = Cores.destaque, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = ajustes.operador,
                onValueChange = { ajustes.operador = it },
                label = { Text("Operador") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ajustes.servidor,
                onValueChange = { ajustes.servidor = it },
                label = { Text("Servidor do Fluxo Vibro (vazio = achar sozinho)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = ajustes.token,
                onValueChange = { ajustes.token = it },
                label = { Text("Senha de ingestão (se o Fluxo Vibro exigir)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "O app acha o Fluxo Vibro sozinho: pelo Wi-Fi (mesma rede do PC) ou pelo cabo USB com " +
                    "adb reverse. O endereço que funcionou fica guardado aqui.",
                color = Cores.textoFraco,
            )
        }
    }
}
