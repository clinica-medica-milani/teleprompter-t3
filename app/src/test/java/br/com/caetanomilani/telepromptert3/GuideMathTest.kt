package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.GuideMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideMathTest {
    @Test fun converteYEmPorcentagem() {
        assertEquals(34, GuideMath.pctFromY(340f, 1000f))
        assertEquals(50, GuideMath.pctFromY(1200f, 2400f))
    }

    @Test fun limitaEntre15e60() {
        assertEquals(15, GuideMath.pctFromY(10f, 1000f))
        assertEquals(60, GuideMath.pctFromY(990f, 1000f))
        assertEquals(15, GuideMath.pctFromY(-50f, 1000f))
        assertEquals(15, GuideMath.pctFromY(100f, 0f))
    }

    @Test fun faixaDeCapturaEToqueSimples() {
        assertTrue(GuideMath.isNearGuide(530f, 500f, 84f))
        assertFalse(GuideMath.isNearGuide(700f, 500f, 84f))
        assertFalse(GuideMath.isDrag(8f, 26f))
        assertTrue(GuideMath.isDrag(-40f, 26f))
    }

    @Test fun fimDoArrasteSalvaValorLimitado() {
        val saved = ArrayList<Int>()
        assertEquals(34, GuideMath.finishDrag(34) { saved.add(it) })
        assertEquals(60, GuideMath.finishDrag(80) { saved.add(it) })
        assertEquals(listOf(34, 60), saved)
    }
}
