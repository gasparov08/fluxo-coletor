package dev.coletor.vibra.coleta

import org.junit.Assert.assertEquals
import org.junit.Test

class ColetaTest {

    @Test
    fun zonasNosLimitesDoGrupo2Rigido() {
        val c = ClasseMaquina.GRUPO2_RIGIDA
        assertEquals(Zona.A, classificar(1.0, c))
        assertEquals(Zona.B, classificar(1.4, c))
        assertEquals(Zona.C, classificar(2.8, c))
        assertEquals(Zona.D, classificar(4.5, c))
        assertEquals(Zona.D, classificar(20.0, c))
    }

    @Test
    fun alarmeDoPonto() {
        val p = Ponto("x", "X", "", alerta = 4.5, perigo = 7.1)
        assertEquals(Estado.NAO_MEDIDO, avaliar(p, null))
        assertEquals(Estado.NORMAL, avaliar(p, Leitura(2.0, 0.1, 0, "t")))
        assertEquals(Estado.ALERTA, avaliar(p, Leitura(4.5, 0.1, 0, "t")))
        assertEquals(Estado.PERIGO, avaliar(p, Leitura(7.1, 0.1, 0, "t")))
    }

    @Test
    fun rotaDemoTemPontosEmOrdem() {
        val r = rotaDemo()
        assertEquals(9, r.pontos.size)
        assertEquals("BA01-MLA-H", r.pontos.first().ponto.id)
        assertEquals("Utilidades > Bomba de água 01", r.pontos.first().caminho)
        assertEquals("CP01-MLOA-H", r.pontos.last().ponto.id)
    }

    @Test
    fun apagarLimpaRotaELeiturasDoCelular() {
        val pasta = java.nio.file.Files.createTempDirectory("coletor").toFile()
        val c = Coletor(pasta)
        c.carregar(montarRota("Planta X", rotaDemo().pontos.take(2).map {
            ItemDeRota(it.conjunto.nome, it.maquina.nome, it.ponto)
        }, "teste", 7L))
        c.registrar(c.rota.pontos.first().ponto.id, Leitura(2.0, 0.1, 0, "t"))
        c.apagar()
        assertEquals(null, c.rota.hierarquiaId)
        assertEquals(0, c.leituras.size)
        val reaberto = Coletor(pasta)
        assertEquals(null, reaberto.rota.hierarquiaId)
        assertEquals(0, reaberto.leituras.size)
    }
}
