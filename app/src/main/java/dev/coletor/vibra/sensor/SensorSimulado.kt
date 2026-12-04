package dev.coletor.vibra.sensor

import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Sensor simulado: gera uma vibração com a velocidade RMS e a frequência escolhidas, mais ruído.
 * Serve para testar rota, alarmes, carregar e descarregar sem máquina e sem sensor.
 *
 * @property velocidadeRms velocidade RMS desejada, em mm/s
 * @property frequencia frequência da vibração, em Hz
 */
class SensorSimulado(
    var velocidadeRms: Double = 2.0,
    var frequencia: Double = 29.5,
    private val taxa: Double = 2560.0,
    private val ruidoG: Double = 0.002,
    private val aleatorio: Random = Random.Default,
) : FonteDeVibracao {

    override val nome: String get() = "Sensor simulado (%.1f mm/s a %.1f Hz)".format(velocidadeRms, frequencia)

    override val taxaMaxima: Double = taxa

    override suspend fun capturar(quantidade: Int, eixo: Eixo): FormaDeOnda {
        // v_pico = v_rms·√2 (mm/s); a_pico = v_pico·2πf (mm/s²) → em g.
        val aPicoG = velocidadeRms * sqrt(2.0) * 2 * PI * frequencia / G_MM_S2
        val amostras = DoubleArray(quantidade) { i ->
            val t = i / taxa
            aPicoG * sin(2 * PI * frequencia * t) + ruidoG * aleatorio.nextDouble(-1.0, 1.0)
        }
        delay((quantidade / taxa * 1000).toLong().coerceAtMost(2000))  // imita o tempo de aquisição
        return FormaDeOnda(amostras, taxa, nome, System.currentTimeMillis())
    }

    private companion object {
        const val G_MM_S2 = 9806.65
    }
}
