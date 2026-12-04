package dev.coletor.vibra.sinal

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Aceleração da gravidade, para converter g em mm/s². */
const val G_EM_MM_S2 = 9806.65

/**
 * FFT radix-2 no lugar (Cooley-Tukey iterativa).
 * [re] e [im] precisam ter o mesmo tamanho, potência de 2.
 */
fun fft(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    require(n == im.size && n > 0 && (n and (n - 1)) == 0) { "tamanho precisa ser potência de 2" }
    // Reordenação por bits invertidos.
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            var t = re[i]; re[i] = re[j]; re[j] = t
            t = im[i]; im[i] = im[j]; im[j] = t
        }
    }
    var tamanho = 2
    while (tamanho <= n) {
        val ang = -2 * PI / tamanho
        val wRe = cos(ang)
        val wIm = sin(ang)
        var inicio = 0
        while (inicio < n) {
            var curRe = 1.0
            var curIm = 0.0
            for (k in 0 until tamanho / 2) {
                val a = inicio + k
                val b = a + tamanho / 2
                val tRe = re[b] * curRe - im[b] * curIm
                val tIm = re[b] * curIm + im[b] * curRe
                re[b] = re[a] - tRe
                im[b] = im[a] - tIm
                re[a] += tRe
                im[a] += tIm
                val novoRe = curRe * wRe - curIm * wIm
                curIm = curRe * wIm + curIm * wRe
                curRe = novoRe
            }
            inicio += tamanho
        }
        tamanho *= 2
    }
}

/** Janela de Hanning com [n] pontos. */
fun hanning(n: Int): DoubleArray = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / n) }

/**
 * Resultado da análise de uma forma de onda de aceleração (em g).
 *
 * @property frequencias frequência de cada linha do espectro, em Hz (de 0 a fs/2)
 * @property amplitudes amplitude de pico de cada linha, em g (corrigida pela janela)
 * @property aceleracaoRms aceleração RMS total, em g (sem a componente contínua)
 * @property velocidadeRms velocidade RMS, em mm/s, na faixa [faixaVelocidade]
 * @property faixaVelocidade faixa usada para a velocidade, em Hz
 * @property picoFrequencia frequência da maior linha do espectro (acima de 1 Hz), em Hz
 */
data class Analise(
    val frequencias: DoubleArray,
    val amplitudes: DoubleArray,
    val aceleracaoRms: Double,
    val velocidadeRms: Double,
    val faixaVelocidade: ClosedFloatingPointRange<Double>,
    val picoFrequencia: Double,
)

/**
 * Analisa uma forma de onda de aceleração em g, amostrada a [taxa] Hz.
 *
 * Usa os primeiros N pontos (N = maior potência de 2 que cabe), tira a média, aplica Hanning e
 * calcula o espectro. A velocidade RMS sai da integração no domínio da frequência (divide por 2πf),
 * somando a energia das linhas entre [velMin] Hz e o menor valor entre [velMax] e fs/2.
 */
fun analisar(onda: DoubleArray, taxa: Double, velMin: Double = 10.0, velMax: Double = 1000.0): Analise {
    var n = 1
    while (n * 2 <= onda.size) n *= 2
    require(n >= 16) { "forma de onda curta demais: ${onda.size} amostras" }

    val media = (0 until n).sumOf { onda[it] } / n
    val janela = hanning(n)
    val re = DoubleArray(n) { (onda[it] - media) * janela[it] }
    val im = DoubleArray(n)
    fft(re, im)

    val somaJanela = janela.sum()
    val somaJanela2 = janela.sumOf { it * it }
    val df = taxa / n
    val linhas = n / 2
    val frequencias = DoubleArray(linhas) { it * df }
    val potencia = DoubleArray(linhas) { re[it] * re[it] + im[it] * im[it] }
    val amplitudes = DoubleArray(linhas) { 2 * sqrt(potencia[it]) / somaJanela }

    // Valor quadrático médio de um lado do espectro (Parseval com correção de energia da janela).
    val fator = 2.0 / (n * somaJanela2)
    var msAcel = 0.0
    var msVel = 0.0
    val topo = minOf(velMax, taxa / 2)
    for (k in 1 until linhas) {
        val ms = fator * potencia[k]
        msAcel += ms
        val f = frequencias[k]
        if (f in velMin..topo) {
            val conv = G_EM_MM_S2 / (2 * PI * f)   // g -> mm/s
            msVel += ms * conv * conv
        }
    }

    var kPico = 1
    for (k in 1 until linhas) {
        if (frequencias[k] >= 1.0 && amplitudes[k] > amplitudes[kPico]) kPico = k
    }

    return Analise(
        frequencias = frequencias,
        amplitudes = amplitudes,
        aceleracaoRms = sqrt(msAcel),
        velocidadeRms = sqrt(msVel),
        faixaVelocidade = velMin..topo,
        picoFrequencia = frequencias[kPico],
    )
}
