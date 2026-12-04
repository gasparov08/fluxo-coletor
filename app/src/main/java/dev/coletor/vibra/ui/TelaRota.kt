package dev.coletor.vibra.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.coletor.vibra.coleta.Coletor
import dev.coletor.vibra.coleta.Estado
import dev.coletor.vibra.coleta.Json
import dev.coletor.vibra.coleta.Leitura
import dev.coletor.vibra.coleta.Ponto
import dev.coletor.vibra.coleta.avaliar
import dev.coletor.vibra.coleta.valorGlobal
import dev.coletor.vibra.envio.Descoberta
import dev.coletor.vibra.envio.FluxoVibro
import java.io.IOException
import dev.coletor.vibra.sensor.FonteDeVibracao
import dev.coletor.vibra.sensor.FormaDeOnda
import dev.coletor.vibra.sinal.Analise
import kotlinx.coroutines.launch

/** Rota: carregar do Fluxo Vibro, coletar ponto a ponto e descarregar. */
@Composable
fun TelaRota(coletor: Coletor, fonte: FonteDeVibracao, ajustes: Ajustes, voltar: () -> Unit) {
    var indice by remember { mutableStateOf<Int?>(null) }
    val i = indice
    if (i == null || i >= coletor.rota.pontos.size) {
        ListaDaRota(coletor, ajustes, voltar) { indice = it }
    } else {
        TelaPonto(coletor, i, fonte, ajustes, aoLista = { indice = null }, aoIr = { indice = it })
    }
}

private fun formatar(p: Ponto, v: Double) = "%.2f %s".format(PT_BR, v, p.unidade)

@Composable
private fun ListaDaRota(coletor: Coletor, ajustes: Ajustes, voltar: () -> Unit, aoEscolher: (Int) -> Unit) {
    val rota = coletor.rota
    val leituras = coletor.leituras
    val coletados = rota.pontos.count { leituras.containsKey(it.ponto.id) }
    val pendentes = coletor.pendentes.size
    val proximo = rota.pontos.indexOfFirst { !leituras.containsKey(it.ponto.id) }
    var mensagem by remember { mutableStateOf<String?>(null) }
    var hierarquias by remember { mutableStateOf<List<Triple<Long, String, Int>>?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()
    var procurando by remember { mutableStateOf(false) }
    var confirmarApagar by remember { mutableStateOf(false) }

    /** Acha o Fluxo Vibro (último endereço, cabo ou Wi-Fi) e guarda o endereço que respondeu. */
    suspend fun conectar(): FluxoVibro {
        procurando = true
        try {
            val achado = Descoberta.procurar(ajustes.servidor)
                ?: throw IOException(
                    "Fluxo Vibro não encontrado. Confira se o PC está ligado, com o Fluxo Vibro aberto, " +
                        "e se o celular está no mesmo Wi-Fi (ou no cabo com adb reverse).",
                )
            ajustes.servidor = achado
            return FluxoVibro(achado, ajustes.token)
        } finally {
            procurando = false
        }
    }

    TelaColetor(
        titulo = rota.nome,
        teclas = {
            Tecla("Voltar", aoTocar = voltar)
            Tecla("Carregar", habilitada = !ocupado) {
                ocupado = true
                escopo.launch {
                    try {
                        hierarquias = Json.hierarquias(conectar().hierarquias())
                    } catch (t: Throwable) {
                        mensagem = "Não foi possível falar com o Fluxo Vibro em ${ajustes.servidor}.\n\n${t.message}"
                    } finally {
                        ocupado = false
                    }
                }
            }
            Tecla("Descarregar", habilitada = !ocupado && pendentes > 0 && rota.hierarquiaId != null) {
                ocupado = true
                escopo.launch {
                    try {
                        val enviar = coletor.pendentes
                        val (ok, erros) = Json.entregues(conectar().descarregar(Json.descarga(enviar, ajustes.operador)))
                        coletor.marcarEnviadas(ok)
                        mensagem = "${ok.size} medição(ões) descarregada(s) no Fluxo Vibro." +
                            if (erros.isEmpty()) "" else "\n\nCom erro:\n" + erros.joinToString("\n")
                    } catch (t: Throwable) {
                        mensagem = "Falha ao descarregar: ${t.message}\n\nAs medições continuam guardadas no celular."
                    } finally {
                        ocupado = false
                    }
                }
            }
            Tecla("Próximo", habilitada = proximo >= 0) { aoEscolher(proximo) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "$coletados de ${rota.pontos.size} coletados · $pendentes a descarregar",
                color = Cores.textoFraco,
            )
            if (rota.hierarquiaId != null || leituras.isNotEmpty()) {
                OutlinedButton(
                    onClick = { confirmarApagar = true },
                    enabled = !ocupado,
                    border = BorderStroke(1.dp, Cores.perigo),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Cores.perigo),
                ) { Text("Apagar rota do celular") }
            }
            if (procurando) Text("Procurando o Fluxo Vibro (cabo ou Wi-Fi)…", color = Cores.destaque)
            Text(
                if (rota.hierarquiaId == null) "Rota de demonstração (toque em Carregar para trazer do Fluxo Vibro)"
                else "Carregada de ${rota.origem}",
                color = Cores.textoFraco,
            )
            LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                var conjuntoAnterior: String? = null
                var maquinaAnterior: String? = null
                rota.pontos.forEachIndexed { idx, pr ->
                    val novoConjunto = pr.conjunto.nome != conjuntoAnterior
                    if (novoConjunto) {
                        conjuntoAnterior = pr.conjunto.nome
                        val nome = pr.conjunto.nome.ifBlank { rota.planta }
                        item { Text(nome, color = Cores.destaque, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
                    }
                    if (novoConjunto || pr.maquina.nome != maquinaAnterior) {
                        maquinaAnterior = pr.maquina.nome
                        val nome = pr.maquina.nome
                        item { Text("  $nome", color = Cores.texto, fontWeight = FontWeight.SemiBold) }
                    }
                    item {
                        val leitura = leituras[pr.ponto.id]
                        val estado = avaliar(pr.ponto, leitura)
                        Row(
                            Modifier.fillMaxWidth().background(Cores.painel).clickable { aoEscolher(idx) }
                                .padding(horizontal = 24.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(12.dp).background(corDoEstado(estado), CircleShape))
                            Text(pr.ponto.nome, modifier = Modifier.padding(start = 12.dp).weight(1f))
                            leitura?.let {
                                Text(
                                    formatar(pr.ponto, valorGlobal(pr.ponto, it)) + if (it.enviada) " ✓" else "",
                                    color = Cores.textoFraco,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    hierarquias?.let { lista ->
        AlertDialog(
            onDismissRequest = { hierarquias = null },
            confirmButton = { TextButton(onClick = { hierarquias = null }) { Text("Cancelar") } },
            title = { Text("Carregar rota do Fluxo Vibro") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (pendentes > 0) {
                        Text("Atenção: $pendentes medição(ões) ainda não descarregada(s) serão apagadas.", color = Cores.alerta)
                    }
                    if (lista.isEmpty()) {
                        Text("Conectado ao Fluxo Vibro em ${ajustes.servidor}, mas ele não tem nenhuma planta. Crie uma no painel do Fluxo Vibro e toque em Carregar de novo.")
                    }
                    lista.forEach { (id, nome, pontos) ->
                        Text(
                            "$nome · $pontos pontos",
                            modifier = Modifier.fillMaxWidth().background(Cores.painel).clickable {
                                hierarquias = null
                                ocupado = true
                                escopo.launch {
                                    try {
                                        coletor.carregar(Json.rotaDoFluxo(conectar().rota(id), ajustes.servidor))
                                        mensagem = "Rota \"$nome\" carregada: ${coletor.rota.pontos.size} pontos."
                                    } catch (t: Throwable) {
                                        mensagem = "Falha ao carregar: ${t.message}"
                                    } finally {
                                        ocupado = false
                                    }
                                }
                            }.padding(12.dp),
                        )
                    }
                }
            },
        )
    }
    if (confirmarApagar) {
        AlertDialog(
            onDismissRequest = { confirmarApagar = false },
            title = { Text("Apagar rota do celular?") },
            text = {
                Text(
                    "A rota \"${rota.nome}\" e as $coletados leitura(s) coletada(s) serão apagadas do celular. " +
                        "O que já foi descarregado continua no Fluxo Vibro." +
                        if (pendentes > 0) "\n\nAtenção: $pendentes leitura(s) ainda NÃO foram descarregadas e serão perdidas." else "",
                    color = if (pendentes > 0) Cores.alerta else Cores.texto,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarApagar = false
                    coletor.apagar()
                    mensagem = "Rota apagada do celular."
                }) { Text("Apagar", color = Cores.perigo) }
            },
            dismissButton = { TextButton(onClick = { confirmarApagar = false }) { Text("Cancelar") } },
        )
    }
    mensagem?.let {
        AlertDialog(
            onDismissRequest = { mensagem = null },
            confirmButton = { TextButton(onClick = { mensagem = null }) { Text("OK") } },
            text = { Text(it) },
        )
    }
}

@Composable
private fun TelaPonto(
    coletor: Coletor,
    indice: Int,
    fonte: FonteDeVibracao,
    ajustes: Ajustes,
    aoLista: () -> Unit,
    aoIr: (Int) -> Unit,
) {
    val rota = coletor.rota
    val pr = rota.pontos[indice]
    var medindo by remember(indice) { mutableStateOf(false) }
    var resultado by remember(indice) { mutableStateOf<Pair<FormaDeOnda, Analise>?>(null) }
    var erro by remember(indice) { mutableStateOf<String?>(null) }
    val escopo = rememberCoroutineScope()
    val leitura = coletor.leituras[pr.ponto.id]
    val estado = avaliar(pr.ponto, leitura)

    TelaColetor(
        titulo = "${indice + 1}/${rota.pontos.size} · ${pr.ponto.nome}",
        teclas = {
            Tecla("Lista", aoTocar = aoLista)
            Tecla("Anterior", habilitada = indice > 0 && !medindo) { aoIr(indice - 1) }
            Tecla(if (medindo) "Medindo…" else "Medir", habilitada = !medindo) {
                medindo = true
                erro = null
                escopo.launch {
                    try {
                        val (o, a) = medir(fonte, ajustes)
                        resultado = o to a
                        coletor.registrar(
                            pr.ponto.id,
                            Leitura(a.velocidadeRms, a.aceleracaoRms, o.instante, o.origem, o.amostras, o.taxa),
                        )
                    } catch (t: Throwable) {
                        erro = t.message ?: t.toString()
                    } finally {
                        medindo = false
                    }
                }
            }
            Tecla("Próximo", habilitada = indice < rota.pontos.size - 1 && !medindo) { aoIr(indice + 1) }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(pr.caminho, color = Cores.textoFraco)
            if (pr.ponto.descricao.isNotBlank()) Text(pr.ponto.descricao, fontWeight = FontWeight.Bold)
            Text(
                "Alerta ${pr.ponto.alerta?.let { formatar(pr.ponto, it) } ?: "-"} · " +
                    "Perigo ${pr.ponto.perigo?.let { formatar(pr.ponto, it) } ?: "-"}",
                color = Cores.textoFraco,
            )
            Row(
                Modifier.fillMaxWidth().background(Cores.painel).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(20.dp).background(corDoEstado(estado), CircleShape))
                Text(
                    leitura?.let { formatar(pr.ponto, valorGlobal(pr.ponto, it)) } ?: "Não medido",
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 12.dp).weight(1f),
                )
                Text(rotuloDoEstado(estado), color = corDoEstado(estado))
            }
            Text(fonte.nome, color = Cores.textoFraco)
            erro?.let { Text("Erro: $it", color = Cores.perigo) }
            resultado?.let { (o, a) ->
                Resultados(o, a)
                Text("Espectro (g pico)", color = Cores.textoFraco)
                Grafico(a.amplitudes, Cores.espectro, comecaEmZero = true)
            }
        }
    }
}

private fun rotuloDoEstado(e: Estado) = when (e) {
    Estado.NAO_MEDIDO -> ""
    Estado.NORMAL -> "Normal"
    Estado.ALERTA -> "Alerta"
    Estado.PERIGO -> "Perigo"
}
