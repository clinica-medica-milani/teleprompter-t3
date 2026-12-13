package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.controller.AxisTracker
import br.com.caetanomilani.telepromptert3.controller.Axes
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.controller.ControllerBinding
import br.com.caetanomilani.telepromptert3.controller.PrompterAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ControllerBindingTest {
    private val def = BindingMap.defaults()

    @Test fun padraoRealDoS22PlusTeclas() {
        assertEquals(PrompterAction.PLAY_PAUSE, def.actionForKey(96, 304))
        assertEquals(PrompterAction.RESTART, def.actionForKey(97, 305))
        assertEquals(PrompterAction.TOGGLE_PANEL, def.actionForKey(109, 314))
        assertNull(def.actionForKey(99, 307)) // BUTTON_X livre
    }

    @Test fun padraoRealDoS22PlusEixosHat() {
        assertEquals(PrompterAction.SPEED_UP, def.actionForAxis(Axes.AXIS_HAT_Y, -1))
        assertEquals(PrompterAction.SPEED_DOWN, def.actionForAxis(Axes.AXIS_HAT_Y, 1))
        assertEquals(PrompterAction.FORWARD, def.actionForAxis(Axes.AXIS_HAT_X, 1))
        assertEquals(PrompterAction.BACKWARD, def.actionForAxis(Axes.AXIS_HAT_X, -1))
        assertNull(def.actionForAxis(Axes.AXIS_HAT_X, 0))
        assertNull(def.actionForAxis(Axes.AXIS_X, 1))
    }

    @Test fun constantesIguaisAoAndroid() {
        assertEquals(android.view.MotionEvent.AXIS_HAT_X, Axes.AXIS_HAT_X)
        assertEquals(android.view.MotionEvent.AXIS_HAT_Y, Axes.AXIS_HAT_Y)
        assertEquals(android.view.MotionEvent.AXIS_X, Axes.AXIS_X)
        assertEquals(android.view.MotionEvent.AXIS_Y, Axes.AXIS_Y)
        assertEquals(android.view.KeyEvent.KEYCODE_BUTTON_A, BindingMap.KEY_BUTTON_A)
        assertEquals(android.view.KeyEvent.KEYCODE_BUTTON_B, BindingMap.KEY_BUTTON_B)
        assertEquals(android.view.KeyEvent.KEYCODE_BUTTON_SELECT, BindingMap.KEY_BUTTON_SELECT)
    }

    @Test fun teclaPorScanCodeQuandoKeyCodeDesconhecido() {
        val k = ControllerBinding.KeyBinding(0, 304)
        assertEquals(true, k.matches(0, 304))
        assertEquals(false, k.matches(0, 305))
        assertEquals(true, ControllerBinding.KeyBinding(96, 304).matches(96, 999))
    }

    @Test fun serializacaoIdaEVolta() {
        def.snapshot().values.filterNotNull().forEach { assertEquals(it, ControllerBinding.parse(it.serialize())) }
        assertNull(ControllerBinding.parse(""))
        assertNull(ControllerBinding.parse("A:15:0"))
        assertNull(ControllerBinding.parse("lixo"))
    }

    @Test fun eixoComZonaMorta() {
        assertNull(ControllerBinding.fromAxisValue(Axes.AXIS_HAT_Y, 0.3f))
        assertEquals(ControllerBinding.AxisBinding(Axes.AXIS_HAT_Y, -1), ControllerBinding.fromAxisValue(Axes.AXIS_HAT_Y, -1f))
        assertEquals(ControllerBinding.AxisBinding(Axes.AXIS_X, 1), ControllerBinding.fromAxisValue(Axes.AXIS_X, 0.6f))
    }

    @Test fun atribuirSemDuplicidade() {
        val m = BindingMap.defaults()
        val lost = m.assign(PrompterAction.RESTART, ControllerBinding.KeyBinding(96, 304))
        assertEquals(PrompterAction.PLAY_PAUSE, lost)
        assertNull(m[PrompterAction.PLAY_PAUSE])
        assertEquals(PrompterAction.RESTART, m.actionForKey(96, 304))
        val lost2 = m.assign(PrompterAction.FORWARD, ControllerBinding.AxisBinding(Axes.AXIS_HAT_Y, -1))
        assertEquals(PrompterAction.SPEED_UP, lost2)
    }

    @Test fun lerDoArmazenamento() {
        val stored = mapOf("PLAY_PAUSE" to "K:99:307", "RESTART" to "")
        val m = BindingMap.fromStrings { stored[it] }
        assertEquals(PrompterAction.PLAY_PAUSE, m.actionForKey(99, 307))
        assertNull(m[PrompterAction.RESTART])
        assertEquals(PrompterAction.TOGGLE_PANEL, m.actionForKey(109, 314)) // não salvo → padrão
    }

    @Test fun rastreadorDeEixoApertaESolta() {
        val t = AxisTracker()
        assertNull(t.update(Axes.AXIS_HAT_Y, 0f))
        assertEquals(AxisTracker.Change(Axes.AXIS_HAT_Y, 0, -1), t.update(Axes.AXIS_HAT_Y, -1f))
        assertNull(t.update(Axes.AXIS_HAT_Y, -1f))
        assertEquals(AxisTracker.Change(Axes.AXIS_HAT_Y, -1, 0), t.update(Axes.AXIS_HAT_Y, 0f))
        assertEquals(AxisTracker.Change(Axes.AXIS_HAT_X, 0, 1), t.update(Axes.AXIS_HAT_X, 1f))
        assertEquals(AxisTracker.Change(Axes.AXIS_HAT_X, 1, -1), t.update(Axes.AXIS_HAT_X, -1f))
    }

    @Test fun acoesRepetiveis() {
        assertEquals(false, PrompterAction.PLAY_PAUSE.repeatable)
        assertEquals(false, PrompterAction.RESTART.repeatable)
        assertEquals(true, PrompterAction.SPEED_UP.repeatable)
        assertEquals(true, PrompterAction.FORWARD.repeatable)
    }
}
