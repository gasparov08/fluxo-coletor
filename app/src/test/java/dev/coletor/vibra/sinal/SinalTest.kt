package dev.coletor.vibra.sinal

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class SinalTest {

    private fun seno(amplitude: Double, freq: Double, taxa: Double, n: Int, deslocamento: Double = 0.0) =
        DoubleArray(n) { deslocamento + amplitude * sin(2 * PI * freq * it / taxa) }

    @Test
    fun fftDeUmImpulsoEhPlana() {
        val re = DoubleArray(8).also { it[0] = 1.0 }
        val im = DoubleArray(8)
        fft(re, im)
        for (k in 0 until 8) {
            assertEquals(1.0, re[k], 1e-12)
            assertEquals(0.0, im[k], 1e-12)
        }
    }

    @Test
    fun fftDeUmSenoTemPicoNaLinhaCerta() {
        val n = 64
        val re = DoubleArray(n) { sin(2 * PI * 5 * it / n) }
        val im = DoubleArray(n)
        fft(re, im)
        val mod = DoubleArray(n / 2) { sqrt(re[it] * re[it] + im[it] * im[it]) }
        assertEquals(5, mod.indices.maxBy { mod[it] })
        assertEquals(n / 2.0, mod[5], 1e-9)
    }

    @Test
    fun senoDeUmGRmsCertoEPicoNaFrequencia() {
        // Calibrador clássico: 1 g de pico a 159,2 Hz, que dá 10 mm/s de pico (7,07 mm/s RMS).
        val taxa = 2048.0
        val onda = seno(1.0, 160.0, taxa, 4096, deslocamento = 1.0)  // a média (gravidade) sai
        val a = analisar(onda, taxa)
        assertEquals(1 / sqrt(2.0), a.aceleracaoRms, 0.01)
        assertEquals(160.0, a.picoFrequencia, taxa / 4096)
        val kPico = a.amplitudes.indices.maxBy { a.amplitudes[it] }
        assertEquals(1.0, a.amplitudes[kPico], 0.02)
        val velEsperada = G_EM_MM_S2 / (2 * PI * 160.0) / sqrt(2.0)
        assertEquals(velEsperada, a.velocidadeRms, velEsperada * 0.02)
    }

    @Test
    fun faixaDeVelocidadeLimitadaPelaMetadeDaTaxa() {
        val a = analisar(seno(0.1, 50.0, 400.0, 2048), 400.0)
        assertEquals(200.0, a.faixaVelocidade.endInclusive, 1e-9)
    }

    @Test
    fun senoForaDaFaixaNaoEntraNaVelocidade() {
        val taxa = 2048.0
        val a = analisar(seno(1.0, 5.0, taxa, 8192), taxa)   // 5 Hz, abaixo de 10 Hz
        assertEquals(0.0, a.velocidadeRms, a.velocidadeRms.coerceAtLeast(1.0) * 0.05)
        assertEquals(true, abs(a.aceleracaoRms - 1 / sqrt(2.0)) < 0.01)
    }
}
