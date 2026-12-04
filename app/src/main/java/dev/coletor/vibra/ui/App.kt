package dev.coletor.vibra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.coletor.vibra.coleta.Coletor
import dev.coletor.vibra.sensor.FonteDeVibracao

/** Raiz do app: menu principal e troca de módulos. O botão Voltar do Android volta ao menu. */
@Composable
fun App(fontes: List<FonteDeVibracao>, coletor: Coletor, ajustes: Ajustes) {
    var fonte by remember { mutableStateOf(fontes.first()) }
    var modulo by remember { mutableStateOf<Modulo?>(null) }
    val voltar = { modulo = null }

    TemaColetor {
        BackHandler(enabled = modulo != null) { voltar() }
        when (modulo) {
            null -> MenuPrincipal(fonte.nome) { modulo = it }
            Modulo.ROTA -> TelaRota(coletor, fonte, ajustes, voltar)
            Modulo.FORA_DE_ROTA -> TelaForaDeRota(fonte, ajustes, voltar)
            Modulo.SENSORES -> TelaSensores(fontes, fonte, { fonte = it }, voltar)
            Modulo.CONFORMIDADE -> TelaConformidade(fonte, ajustes, voltar)
            Modulo.CONFIGURACAO -> TelaConfiguracao(ajustes, voltar)
        }
    }
}
