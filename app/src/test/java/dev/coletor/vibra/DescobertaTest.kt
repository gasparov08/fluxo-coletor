package dev.coletor.vibra

import dev.coletor.vibra.envio.Descoberta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DescobertaTest {
    @Test
    fun candidatosDaMesmaFaixaSemOProprioCelular() {
        val c = Descoberta.candidatos("192.168.1.37")
        assertEquals(253, c.size)
        assertTrue("192.168.1.104" in c)
        assertFalse("192.168.1.37" in c)
    }

    @Test
    fun enderecoInvalidoNaoGeraCandidatos() {
        assertTrue(Descoberta.candidatos("abc").isEmpty())
    }
}
