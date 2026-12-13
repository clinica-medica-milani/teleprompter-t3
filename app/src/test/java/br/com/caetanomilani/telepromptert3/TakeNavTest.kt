package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.RestartGesture
import br.com.caetanomilani.telepromptert3.core.RestartGesture.Result
import br.com.caetanomilani.telepromptert3.core.TakeNav
import org.junit.Assert.assertEquals
import org.junit.Test

class TakeNavTest {
    private val tops = listOf(0f, 600f, 1500f)
    private val near = 48f

    @Test fun meioDoTakeVoltaAoInicioDele() {
        assertEquals(600f, TakeNav.takeStartTarget(tops, 1000f, near), 0f)
        assertEquals(1500f, TakeNav.takeStartTarget(tops, 2200f, near), 0f)
    }

    @Test fun jaNoComecoDoTakeVaiParaOAnterior() {
        assertEquals(600f, TakeNav.takeStartTarget(tops, 1500f, near), 0f)
        assertEquals(600f, TakeNav.takeStartTarget(tops, 1530f, near), 0f)
        assertEquals(0f, TakeNav.takeStartTarget(tops, 610f, near), 0f)
    }

    @Test fun semMarcadoresVoltaAoInicioDoRoteiro() {
        assertEquals(0f, TakeNav.takeStartTarget(emptyList(), 900f, near), 0f)
    }

    @Test fun antesDoPrimeiroMarcadorVoltaAoInicio() {
        assertEquals(0f, TakeNav.takeStartTarget(listOf(400f, 900f), 300f, near), 0f)
    }

    @Test fun marcadoresForaDeOrdemSaoOrdenados() {
        assertEquals(600f, TakeNav.takeStartTarget(listOf(1500f, 0f, 600f), 1000f, near), 0f)
    }

    @Test fun toqueCurtoEInicioDoTake() {
        val g = RestartGesture()
        g.down(1000); assertEquals(Result.TAKE_START, g.up(1100))
    }

    @Test fun toqueDuploEInicioDoRoteiro() {
        val g = RestartGesture()
        g.down(1000); assertEquals(Result.TAKE_START, g.up(1080))
        g.down(1250); assertEquals(Result.SCRIPT_START, g.up(1330))
    }

    @Test fun doisToquesLentosSaoDoisInicioDeTake() {
        val g = RestartGesture()
        g.down(1000); assertEquals(Result.TAKE_START, g.up(1080))
        g.down(1700); assertEquals(Result.TAKE_START, g.up(1780))
    }

    @Test fun segurarEInicioDoRoteiroUmaVezSo() {
        val g = RestartGesture()
        g.down(1000)
        assertEquals(Result.NONE, g.checkLong(1300))
        assertEquals(Result.SCRIPT_START, g.checkLong(1600))
        assertEquals(Result.NONE, g.checkLong(1700))
        assertEquals(Result.NONE, g.up(1900))
        // próximo toque curto não vira "duplo"
        g.down(2000); assertEquals(Result.TAKE_START, g.up(2050))
    }

    @Test fun soltarDepoisDe600msSemTimerTambemEInicioDoRoteiro() {
        val g = RestartGesture()
        g.down(1000); assertEquals(Result.SCRIPT_START, g.up(1650))
    }
}
