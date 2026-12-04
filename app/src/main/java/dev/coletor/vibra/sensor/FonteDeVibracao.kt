package dev.coletor.vibra.sensor

/**
 * Uma forma de onda de aceleração capturada por um sensor.
 *
 * @property amostras aceleração em g, uma por amostra
 * @property taxa taxa de amostragem efetiva, em Hz
 * @property origem de onde veio (nome do sensor), para mostrar e registrar
 * @property instante hora da captura, em milissegundos desde 1970
 */
class FormaDeOnda(
    val amostras: DoubleArray,
    val taxa: Double,
    val origem: String,
    val instante: Long,
)

/**
 * A "porta" única do app para qualquer sensor de vibração.
 *
 * Cada sensor é um adaptador: o acelerômetro do celular (só para desenvolver), o SKF QuickCollect
 * CMDT 391 por Bluetooth e, no futuro, o sensor próprio. O resto do app só conhece esta interface.
 */
interface FonteDeVibracao {
    /** Nome para mostrar na tela. */
    val nome: String

    /** Taxa máxima que o sensor promete, em Hz. */
    val taxaMaxima: Double

    /** Captura [quantidade] amostras de aceleração. Suspende até terminar. */
    suspend fun capturar(quantidade: Int, eixo: Eixo): FormaDeOnda
}

enum class Eixo { X, Y, Z }
