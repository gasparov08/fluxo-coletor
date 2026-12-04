package dev.coletor.vibra.sensor

import dev.coletor.vibra.sensor.cmdt.ClienteCmdt
import dev.coletor.vibra.sensor.cmdt.Cmdt

/**
 * O SKF QuickCollect CMDT 391 como sensor da rota. A conexão é feita na tela Sensores; aqui só
 * se pede a forma de onda em g.
 *
 * A taxa de 2560 Hz cobre a faixa de velocidade da ISO 10816 (até 1000 Hz). O sensor tem um eixo
 * só, então o eixo escolhido nos ajustes é ignorado.
 */
class QuickCollect(val cliente: ClienteCmdt) : FonteDeVibracao {
    override val nome: String
        get() = "SKF QuickCollect" + (cliente.nome?.let { " ($it)" } ?: "")

    override val taxaMaxima: Double = TAXA.toDouble()

    override suspend fun capturar(quantidade: Int, eixo: Eixo): FormaDeOnda {
        val q = Cmdt.QUANTIDADES.firstOrNull { it >= quantidade } ?: Cmdt.QUANTIDADES.last()
        val r = cliente.capturarParaRota(TAXA, q)
        val amostras = if (r.tempo.size > quantidade) r.tempo.copyOf(quantidade) else r.tempo
        return FormaDeOnda(amostras, r.taxa.toDouble(), nome, System.currentTimeMillis())
    }

    private companion object { const val TAXA = 2560 }
}
