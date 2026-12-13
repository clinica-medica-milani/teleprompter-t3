package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.GuideDrag
import br.com.caetanomilani.telepromptert3.core.GuideMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideDragTest {
    // tela de 1000 px, faixa de captura 32 px, touchSlop 10 px
    private val h = 1000f
    private fun drag() = GuideDrag(grabPx = 32f, slopPx = 10f)

    @Test fun arrasteContinuoAtualizaACadaMove() {
        val d = drag()
        assertTrue(d.down(350f, 350f, 35, true, h))
        assertNull(d.move(355f, h)) // abaixo do slop
        assertFalse(d.isDragging)
        assertEquals(37, d.move(370f, h)) // cruzou o slop
        assertTrue(d.isDragging)
        // vários MOVE seguidos: a posição CONTINUA acompanhando (bug da v0.3.1: congelava aqui)
        val seen = ArrayList<Int>()
        var y = 370f
        repeat(20) { y += 20f; d.move(y, h)?.let { seen.add(it) } }
        assertEquals(20, seen.size)
        assertEquals((39..77 step 2).toList(), seen)
        assertEquals(77, d.pct)
        assertEquals(77, d.finish()) // salvo no fim
        assertFalse(d.isGrabbed)
    }

    @Test fun arrasteParaCimaEVolta() {
        val d = drag()
        d.down(500f, 500f, 50, true, h)
        assertEquals(40, d.move(400f, h))
        assertEquals(20, d.move(200f, h))
        assertEquals(60, d.move(600f, h))
        assertNull(d.move(600f, h)) // sem mudança, sem evento
        assertEquals(60, d.finish())
    }

    @Test fun semPuloAoPegarPertoDaGuia() {
        val d = drag()
        d.down(380f, 350f, 35, true, h) // encostou 30 px abaixo da guia
        assertEquals(37, d.move(400f, h)) // +20 px de dedo = +20 px de guia (não pula para 40%)
    }

    @Test fun toqueSimplesNaGuiaNaoViraArraste() {
        val d = drag()
        assertTrue(d.down(352f, 350f, 35, true, h))
        assertNull(d.move(356f, h))
        assertNull(d.move(348f, h))
        assertFalse(d.isDragging)
        assertNull(d.finish()) // nada a salvar; o toque segue a regra de toque
        assertEquals(35, d.pct)
    }

    @Test fun foraDaFaixaOuGuiaDesligadaNaoPega() {
        val d = drag()
        assertFalse(d.down(500f, 350f, 35, true, h))
        assertNull(d.move(900f, h))
        assertNull(d.finish())
        assertFalse(d.down(350f, 350f, 35, false, h))
        assertFalse(d.down(350f, 350f, 35, true, 0f))
    }

    @Test fun limites5a95() {
        val d = drag()
        d.down(500f, 500f, 50, true, h)
        assertEquals(95, d.move(1400f, h))
        assertNull(d.move(1600f, h)) // já no máximo
        assertEquals(5, d.move(-400f, h))
        assertEquals(5, d.finish())
        assertEquals(5, GuideMath.MIN_PCT)
        assertEquals(95, GuideMath.MAX_PCT)
        val e = drag()
        e.down(950f, 950f, 95, true, h) // guia lá embaixo ainda pode ser pega e arrastada
        assertEquals(90, e.move(900f, h))
    }

    @Test fun cancelarNoMeioSalvaPosicaoAtual() {
        val d = drag()
        d.down(500f, 500f, 50, true, h)
        d.move(560f, h)
        assertEquals(56, d.finish()) // ex.: 2º dedo entrou (vira pinça) ou ACTION_CANCEL
        assertNull(d.move(700f, h)) // depois de terminar, MOVE não mexe mais
    }
}
