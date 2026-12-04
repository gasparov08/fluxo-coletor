package dev.coletor.vibra.coleta

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * A rota carregada e as leituras coletadas, guardadas em arquivos no celular: a coleta não se perde
 * se o app fechar. Equivale à memória de rotas de um coletor portátil.
 */
class Coletor(private val pasta: File) {
    var rota by mutableStateOf(rotaDemo())
        private set
    val leituras = mutableStateMapOf<String, Leitura>()

    private val arquivoRota get() = File(pasta, "rota.json")
    private val arquivoLeituras get() = File(pasta, "leituras.json")

    init {
        runCatching {
            if (arquivoRota.exists()) rota = Json.rotaDoArquivo(arquivoRota.readText())
            if (arquivoLeituras.exists()) leituras.putAll(Json.leiturasDoArquivo(arquivoLeituras.readText()))
        }
    }

    /** Leituras ainda não descarregadas no Fluxo Vibro. */
    val pendentes: Map<String, Leitura> get() = leituras.filterValues { !it.enviada }

    /** Troca a rota (carregar). As leituras da rota anterior são apagadas. */
    fun carregar(nova: Rota) {
        rota = nova
        leituras.clear()
        salvar()
    }

    /** Apaga a rota e as leituras do celular (inclusive as não descarregadas) e volta à rota demo. */
    fun apagar() {
        rota = rotaDemo()
        leituras.clear()
        arquivoRota.delete()
        arquivoLeituras.delete()
    }

    fun registrar(pontoId: String, leitura: Leitura) {
        leituras[pontoId] = leitura
        salvar()
    }

    fun marcarEnviadas(ids: Set<String>) {
        ids.forEach { id -> leituras[id]?.let { leituras[id] = it.comoEnviada() } }
        salvar()
    }

    private fun salvar() {
        arquivoRota.writeText(Json.rotaParaArquivo(rota))
        arquivoLeituras.writeText(Json.leiturasParaArquivo(leituras))
    }
}
