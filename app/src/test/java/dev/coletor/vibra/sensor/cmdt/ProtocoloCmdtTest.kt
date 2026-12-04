package dev.coletor.vibra.sensor.cmdt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Os mesmos casos do test_qc_protocol.py, com pacotes sintéticos (sem o sensor). */
class ProtocoloCmdtTest {

    private fun buf(n: Int): ByteBuffer = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun pedacos(b: ByteArray, n: Int) = (b.indices step n).map { b.copyOfRange(it, minOf(b.size, it + n)) }

    @Test fun statusDados() {
        val st = StatusDados.de(bytes(0b0001, 0x35, 0b0001_0001, 0x2A, 0, 0, 0b00_001_100, 2))
        assertTrue(st.formaCapturando); assertFalse(st.tresEmUmCapturando)
        assertEquals(25600, st.taxa); assertEquals(2048, st.quantidade)
        assertTrue(st.aoVivo); assertEquals(2, st.icp)
        assertEquals(Triple(2, 2, 2), Triple(st.bandaEnvelope, st.vista, st.unidade))
        assertEquals(Triple(4, 1, 0), Triple(st.deteccao, st.passaAlta, st.janela))
        assertEquals(5, st.valorDe(Cmdt.CMD_TAXA))
    }

    @Test fun statusDeFirmwareCurto() {
        val st = StatusDados.de(bytes(8, 0, 0, 1))
        assertTrue(st.tresEmUmPronto); assertNull(st.deteccao)
    }

    @Test fun global() {
        val b = buf(13).putFloat(2.5f).putFloat(0.75f).putFloat(41.2f).put(2)
        val g = Global.de(b.array())
        assertEquals(2.5, g.velocidade, 1e-6); assertEquals(0.75, g.envelope, 1e-6)
        assertEquals(41.2, g.temperatura, 1e-3); assertTrue(g.sobrecarga)
    }

    private fun secao(tipo: Int, linhas: Int, escala: Float, bin0: Int, valores: IntArray): ByteArray {
        val b = buf(20 + valores.size * 2)
        b.put(0, tipo.toByte()); b.put(1, linhas.toByte()); b.putFloat(8, escala); b.putShort(12, bin0.toShort())
        b.position(20); valores.forEach { b.putShort(it.toShort()) }
        return b.array()
    }

    private fun montar3em1(): ByteArray {
        val cab = buf(20).putFloat(1.8f).putFloat(0.4f).putFloat(35f).array()
        val vel = IntArray(400).also { it[23] = 1000 }  // bin 24 → 60 Hz
        val env = IntArray(800).also { it[99] = 500 }   // bin 100 → 250 Hz
        return cab + secao(0, 2, 0.01f, 0, vel) + secao(1, 3, 0.002f, 0, env)
    }

    @Test fun tresEmUmComQualquerMtu() {
        for (mtu in listOf(20, 64, 244)) {
            val dados = montar3em1()
            assertEquals(Cmdt.TOTAL_3EM1, dados.size)
            val m = MontadorTresEmUm()
            var r: TresEmUm? = null
            pedacos(dados, mtu).forEach { r = m.alimentar(it) ?: r }
            val res = assertNotNull(r).let { r!! }
            assertEquals(401, res.velocidade.valores.size); assertEquals(801, res.envelope.valores.size)
            assertEquals(60.0, res.velocidade.pico().first, 1e-9); assertEquals(10.0, res.velocidade.pico().second, 1e-4)
            assertEquals(250.0, res.envelope.pico().first, 1e-9); assertEquals(1.0, res.envelope.pico().second, 1e-4)
            assertEquals(35.0, res.global.temperatura, 1e-4)
        }
    }

    private fun bloco(escala: Float, n: Int, global24: Int, amostras: List<Int>): ByteArray {
        val b = buf(Cmdt.BYTES_BLOCO).putFloat(escala)
        b.put(4, n.toByte())
        b.put(5, (global24 and 0xFF).toByte()); b.put(6, (global24 shr 8 and 0xFF).toByte()); b.put(7, (global24 shr 16).toByte())
        b.position(8); amostras.forEach { b.putShort(it.toShort()) }
        return b.array()
    }

    @Test fun assinaturaTempoEEspectro() {
        val st = StatusDados.de(bytes(1, 0x25, 0, 0x08, 0, 0, 0, 2)) // 25600 Hz, 1024 amostras, ambos, g
        val m = MontadorAssinatura(st)
        assertEquals(4, m.blocosTempo); assertEquals(2, m.blocosEspectro)
        assertEquals(6 * 520, m.bytesEsperados)
        val escala = 1f / 1000
        val seno = List(1024) { (1000 * sin(2 * PI * 100 * it / 25600)).roundToInt() }
        var dados = ByteArray(0)
        for (k in 0 until 4) dados += bloco(escala, k, 10, seno.subList(k * 256, (k + 1) * 256))
        val esp = MutableList(512) { 0 }.also { it[4] = 707 }
        dados += bloco(escala, 4, 10, esp.subList(0, 256)) + bloco(escala, 5, 10, esp.subList(256, 512))
        var r: ResultadoAssinatura? = null
        pedacos(dados, 20).forEach { r = m.alimentar(it) ?: r }
        val res = r!!
        assertEquals(1024, res.tempo.size); assertEquals(1.0 / 25600, res.dt, 1e-12)
        assertEquals(1.0, res.tempo.max(), 1e-3)
        assertEquals((1024 / 2.56 + 1).toInt(), res.espectro.size)
        assertEquals(25.0, res.df, 1e-9); assertEquals(0.707, res.espectro[4], 1e-4)
        assertEquals(escala.toDouble() * (10 shl 8), res.global, 1e-6)
    }

    @Test fun diagnostico() {
        val m = MontadorDiagnostico()
        val p0 = bytes(79, 0, 0, 0) + buf(16).putInt(11).putInt(47200).putInt(123456).putInt(999).array()
        val p1 = bytes(79, 1, 87, 0) + buf(16).putFloat(3.9f).putFloat(1.01f).putFloat(0.99f).putFloat(1.02f).array()
        val p2 = bytes(79, 2, 0, 0) + buf(12).putFloat(30f).putFloat(25f).putFloat(24f).array()
        val p3 = bytes(79, 3, 0, 0) + buf(16).putFloat(0f).putFloat(0f).putFloat(1f).putInt(20240501).array()
        assertNull(m.alimentar(p0)); assertNull(m.alimentar(p1)); assertNull(m.alimentar(p2))
        val d = m.alimentar(p3)!!
        assertEquals(47200, d["rev_mk24"]); assertEquals(87, d["bateria_pct"])
        assertEquals(20240501, d["data_calibracao_bruta"])
    }

    @Test fun informacoesDoAparelho() {
        assertEquals("12345", Cmdt.serial("12345\u0000\u0000".toByteArray()))
        assertEquals("CMDT 391", Cmdt.modelo("5".toByteArray()))
        assertEquals("CMDT 391-Ex", Cmdt.modelo("6".toByteArray()))
        assertEquals(7 to 47159, Cmdt.firmware(buf(8).putInt(7).putInt(47159).array()))
    }

    @Test fun travasDeSeguranca() {
        val erro = runCatching { Cmdt.comandoControle(1) }.exceptionOrNull()
        assertTrue(erro is IllegalArgumentException)
        assertEquals(listOf<Byte>(79, 0, 0, 0, 0), Cmdt.comandoControle(79).toList())
        assertTrue(Cmdt.ESCREVIVEIS.none { it in Cmdt.SERVICOS_PROIBIDOS })
    }
}
