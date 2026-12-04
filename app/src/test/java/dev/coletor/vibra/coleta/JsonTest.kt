package dev.coletor.vibra.coleta

import dev.coletor.vibra.sensor.Eixo
import dev.coletor.vibra.sensor.SensorSimulado
import dev.coletor.vibra.sinal.analisar
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTest {

    private val respostaDoFluxo = """
        {"formato":1,"hierarquia_id":8,"nome":"Planta Teste","gerada_em":"x","avisos":[],
         "pontos":[
          {"id":11,"nome":"MLA H","descricao":"","unidade":"mm/s","maquina":"Bomba 01","conjunto":"Utilidades","alerta":4.5,"perigo":7.1},
          {"id":12,"nome":"MLA A","descricao":"","unidade":"g","maquina":"Bomba 01","conjunto":"Utilidades","alerta":null,"perigo":null},
          {"id":13,"nome":"MLA H","descricao":"","unidade":"mm/s","maquina":"Compressor","conjunto":"Ar","alerta":4.5,"perigo":7.1}
         ]}
    """.trimIndent()

    @Test
    fun rotaDoFluxoAgrupaPorConjuntoEMaquina() {
        val r = Json.rotaDoFluxo(respostaDoFluxo, "http://127.0.0.1:8000")
        assertEquals(8L, r.hierarquiaId)
        assertEquals(listOf("Utilidades", "Ar"), r.conjuntos.map { it.nome })
        assertEquals(listOf("11", "12", "13"), r.pontos.map { it.ponto.id })
        assertEquals("g", r.pontos[1].ponto.unidade)
        assertNull(r.pontos[1].ponto.alerta)
    }

    @Test
    fun rotaELeiturasSobrevivemAoArquivo() {
        val r = Json.rotaDoFluxo(respostaDoFluxo, "http://127.0.0.1:8000")
        val volta = Json.rotaDoArquivo(Json.rotaParaArquivo(r))
        assertEquals(r.pontos.map { it.ponto }, volta.pontos.map { it.ponto })
        assertEquals(8L, volta.hierarquiaId)

        val l = Leitura(2.5, 0.05, 1_700_000_000_000, "teste", doubleArrayOf(0.1, -0.2), 2560.0)
        val lido = Json.leiturasDoArquivo(Json.leiturasParaArquivo(mapOf("11" to l)))["11"]!!
        assertEquals(2.5, lido.velocidadeRms, 0.0)
        assertEquals(2, lido.onda.size)
        assertEquals(false, lido.enviada)
    }

    @Test
    fun descargaLevaPontoTempoTaxaEOnda() {
        val l = Leitura(2.5, 0.05, 1_700_000_000_000, "teste", doubleArrayOf(0.1, -0.2), 2560.0)
        val m = JSONObject(Json.descarga(mapOf("11" to l), "Lucas")).getJSONArray("medicoes").getJSONObject(0)
        assertEquals(11L, m.getLong("ponto_id"))
        assertEquals(1_700_000_000.0, m.getDouble("ts"), 1e-6)
        assertEquals(2560.0, m.getDouble("taxa_amostragem"), 0.0)
        assertEquals(2, m.getJSONArray("onda").length())
    }

    @Test
    fun entreguesSeparaErros() {
        val (ok, erros) = Json.entregues(
            """{"gravadas":1,"resultados":[{"ponto_id":11,"medicao_id":5},{"ponto_id":12,"repetida":true},""" +
                """{"ponto_id":99,"erro":"ponto não existe"}]}""",
        )
        assertEquals(setOf("11", "12"), ok)
        assertTrue(erros.single().contains("99"))
    }

    @Test
    fun sensorSimuladoEntregaAVelocidadePedida() = runBlocking {
        val s = SensorSimulado(velocidadeRms = 6.0, frequencia = 29.5, ruidoG = 0.0)
        val o = s.capturar(4096, Eixo.Z)
        val a = analisar(o.amostras, o.taxa)
        assertEquals(6.0, a.velocidadeRms, 6.0 * 0.03)
        assertEquals(29.5, a.picoFrequencia, o.taxa / 4096)
    }
}
