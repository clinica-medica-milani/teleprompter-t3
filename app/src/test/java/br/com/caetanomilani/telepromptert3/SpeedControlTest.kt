package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.SpeedControl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedControlTest {
    @Test fun acelerarPersisteNaHora() {
        val saved = mutableListOf<Int>()
        val n = SpeedControl.adjust(30, up = true) { saved += it }
        assertEquals(32, n); assertEquals(listOf(32), saved)
    }

    @Test fun desacelerarPersisteNaHora() {
        val saved = mutableListOf<Int>()
        var lvl = 30
        repeat(3) { lvl = SpeedControl.adjust(lvl, up = false) { saved += it } }
        assertEquals(24, lvl); assertEquals(listOf(28, 26, 24), saved)
    }

    @Test fun limitesNaoGravamDeNovo() {
        val saved = mutableListOf<Int>()
        assertEquals(100, SpeedControl.adjust(100, up = true) { saved += it })
        assertEquals(1, SpeedControl.adjust(1, up = false) { saved += it })
        assertTrue(saved.isEmpty())
        assertEquals(100, SpeedControl.adjust(99, up = true) { saved += it })
        assertEquals(listOf(100), saved)
    }
}
