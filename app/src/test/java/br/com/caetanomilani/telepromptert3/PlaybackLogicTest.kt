package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.PlaybackLogic
import br.com.caetanomilani.telepromptert3.core.PlaybackLogic.Next
import br.com.caetanomilani.telepromptert3.core.PlaybackLogic.State
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackLogicTest {
    @Test fun primeiroStartNoInicioFazContagem() {
        assertEquals(Next.START_COUNTDOWN, PlaybackLogic.onPlayPause(State.PAUSED, 0f, 3))
    }

    @Test fun semContagemConfiguradaComecaNaHora() {
        assertEquals(Next.START_NOW, PlaybackLogic.onPlayPause(State.PAUSED, 0f, 0))
    }

    @Test fun retomarNoMeioEImediatoSemContagem() {
        assertEquals(Next.START_NOW, PlaybackLogic.onPlayPause(State.PAUSED, 850f, 3))
        assertEquals(Next.START_NOW, PlaybackLogic.onPlayPause(State.PAUSED, 2f, 5))
    }

    @Test fun okRodandoPausa() {
        assertEquals(Next.PAUSE, PlaybackLogic.onPlayPause(State.PLAYING, 500f, 3))
    }

    @Test fun okDuranteContagemCancela() {
        assertEquals(Next.PAUSE, PlaybackLogic.onPlayPause(State.COUNTING, 0f, 3))
    }

    @Test fun cicloCompletoOkPausaOkRetoma() {
        var state = State.PAUSED
        var offset = 0f
        // 1º OK: contagem
        assertEquals(Next.START_COUNTDOWN, PlaybackLogic.onPlayPause(state, offset, 3))
        state = State.PLAYING; offset = 1200f
        // 2º OK: pausa onde está
        assertEquals(Next.PAUSE, PlaybackLogic.onPlayPause(state, offset, 3))
        state = State.PAUSED
        // 3º OK: retoma imediatamente, mesma posição
        assertEquals(Next.START_NOW, PlaybackLogic.onPlayPause(state, offset, 3))
    }

    @Test fun playNoFimRecomecaDoInicioComContagem() {
        val o = PlaybackLogic.startOffset(4000f, 4000f)
        assertEquals(0f, o, 0f)
        assertEquals(Next.START_COUNTDOWN, PlaybackLogic.onPlayPause(State.PAUSED, o, 3))
        assertEquals(1500f, PlaybackLogic.startOffset(1500f, 4000f), 0f)
    }
}
