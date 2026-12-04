package dev.coletor.vibra.sensor.cmdt

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class CapturaTest {
    @Test fun gravaBrutoResumoCsvEZip() {
        val raiz = Files.createTempDirectory("captura").toFile()
        val c = Captura(raiz)
        c.registrar("write", Cmdt.CH_DADOS_CTRL, byteArrayOf(18, 0), "primeiro \"comando\"")
        c.registrar("notify", Cmdt.CH_DADOS_STATUS, byteArrayOf(1, 0x25, 0, 8))
        c.resumo["info"] = mapOf("modelo" to "CMDT 391", "firmware" to (7 to 47159), "bateria_pct" to 87)
        c.resumo["valores"] = listOf(1.5, Double.NaN)
        c.csv("ao_vivo", listOf("t_s", "v"), listOf(listOf(0.0, 1.25)))
        assertEquals("ao_vivo-2.csv", c.csv("ao_vivo", listOf("t_s", "v"), emptyList()).name)

        val linhas = File(c.pasta, "raw.jsonl").readLines()
        assertEquals(2, linhas.size)
        val l0 = JSONObject(linhas[0])
        assertEquals("write", l0.getString("kind")); assertEquals("1200", l0.getString("hex"))
        assertEquals("primeiro \"comando\"", l0.getString("note")); assertEquals(2, l0.getInt("len"))

        val zip = c.zipar(File(raiz, "saida/c.zip"))
        val resumo = JSONObject(File(c.pasta, "resumo.json").readText())
        assertEquals(87, resumo.getJSONObject("info").getInt("bateria_pct"))
        assertEquals(47159, resumo.getJSONObject("info").getJSONArray("firmware").getInt(1))
        assertTrue(resumo.getJSONArray("valores").isNull(1))
        ZipFile(zip).use { z ->
            val nomes = z.entries().toList().map { it.name.substringAfter('/') }.toSet()
            assertTrue(nomes.containsAll(setOf("raw.jsonl", "resumo.json", "ao_vivo.csv", "ao_vivo-2.csv")))
        }
        c.fechar()
        raiz.deleteRecursively()
    }
}
