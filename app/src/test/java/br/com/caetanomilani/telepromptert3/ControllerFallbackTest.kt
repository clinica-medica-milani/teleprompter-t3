package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.controller.ControllerBinding
import br.com.caetanomilani.telepromptert3.controller.PrompterAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ControllerFallbackTest {
    @Test fun okDoControlePadraoEPlayPausa() {
        assertEquals(PrompterAction.PLAY_PAUSE, BindingMap.defaults().actionForKeyOrFallback(96, 304))
    }

    @Test fun teclasDeConfirmarEMidiaViramPlayPausa() {
        val d = BindingMap.defaults()
        listOf(23, 66, 62, 85, 126, 127).forEach { assertEquals("tecla $it", PrompterAction.PLAY_PAUSE, d.actionForKeyOrFallback(it, 0)) }
    }

    @Test fun calibracaoTemPrioridadeSobreOFallback() {
        val m = BindingMap.defaults()
        m.assign(PrompterAction.SPEED_UP, ControllerBinding.KeyBinding(66, 28))
        assertEquals(PrompterAction.SPEED_UP, m.actionForKeyOrFallback(66, 28))
    }

    @Test fun teclaDesconhecidaNaoFazNada() {
        assertNull(BindingMap.defaults().actionForKeyOrFallback(99, 307))
    }
}
