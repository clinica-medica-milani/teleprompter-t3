package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.Acordeao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AcordeaoTest {
    @Test fun tocarAbreETocarDeNovoFecha() {
        val a = Acordeao.tocar(null, "x")
        assertEquals("x", a)
        assertNull(Acordeao.tocar(a, "x"))
    }

    @Test fun abrirOutroFechaOQueEstavaAberto() {
        var a: String? = Acordeao.tocar(null, "x")
        a = Acordeao.tocar(a, "y")
        assertEquals("y", a)
        assertFalse(Acordeao.estaAberto(a, "x"))
        assertTrue(Acordeao.estaAberto(a, "y"))
    }

    @Test fun soUmAbertoEmQualquerSequencia() {
        val ids = listOf("a", "b", "c", "painel:1")
        var aberto: String? = null
        for (id in listOf("a", "b", "b", "c", "painel:1", "a", "a", "c")) {
            aberto = Acordeao.tocar(aberto, id)
            assertTrue(ids.count { Acordeao.estaAberto(aberto, it) } <= 1)
        }
    }

    @Test fun tudoFechadoNoComeco() {
        assertFalse(Acordeao.estaAberto(null, "a"))
    }

    @Test fun apagadoFechaOAcordeao() {
        assertEquals("a", Acordeao.validar("a", listOf("a", "b")))
        assertNull(Acordeao.validar("a", listOf("b")))
        assertNull(Acordeao.validar(null, listOf("a")))
    }
}
