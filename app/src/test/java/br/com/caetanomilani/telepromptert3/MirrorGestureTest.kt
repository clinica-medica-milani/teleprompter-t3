package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.MirrorGesture
import br.com.caetanomilani.telepromptert3.core.MirrorGesture.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorGestureTest {
    private val t = 52f // limiar em px (1 px = 1 dp nos testes)

    private fun tracker(onGuide: Boolean = false) = MirrorGesture.Tracker(500f, 1000f, t, onGuide)

    @Test fun quatroDirecoesFisicas() {
        assertEquals(Kind.H_OFF, MirrorGesture.classify(120f, 0f, t)) // esquerda → direita
        assertEquals(Kind.H_ON, MirrorGesture.classify(-120f, 0f, t)) // direita → esquerda
        assertEquals(Kind.V_OFF, MirrorGesture.classify(0f, 120f, t)) // cima → baixo
        assertEquals(Kind.V_ON, MirrorGesture.classify(0f, -120f, t)) // baixo → cima
        assertEquals("Espelho H: Normal", Kind.H_OFF.hud)
        assertEquals("Espelho H: Ligado", Kind.H_ON.hud)
        assertEquals("Espelho V: Normal", Kind.V_OFF.hud)
        assertEquals("Espelho V: Ligado", Kind.V_ON.hud)
    }

    @Test fun idempotenteAoRepetir() {
        var s = MirrorGesture.apply(Kind.H_ON, mirrorH = false, mirrorV = false)
        assertEquals(true to false, s)
        s = MirrorGesture.apply(Kind.H_ON, s.first, s.second)
        assertEquals(true to false, s) // repetir ← mantém ligado (não alterna)
        s = MirrorGesture.apply(Kind.H_ON, s.first, s.second)
        assertEquals(true to false, s)
        var v = MirrorGesture.apply(Kind.V_OFF, true, false)
        assertEquals(true to false, v)
        v = MirrorGesture.apply(Kind.V_OFF, v.first, v.second)
        assertEquals(true to false, v)
    }

    @Test fun trocaNoSentidoContrario() {
        var s = MirrorGesture.apply(Kind.H_ON, false, false)
        s = MirrorGesture.apply(Kind.H_OFF, s.first, s.second)
        assertEquals(false to false, s)
        s = MirrorGesture.apply(Kind.V_ON, s.first, s.second)
        assertEquals(false to true, s)
        s = MirrorGesture.apply(Kind.V_OFF, s.first, s.second)
        assertEquals(false to false, s)
        // H não mexe em V e vice-versa
        assertEquals(true to true, MirrorGesture.apply(Kind.H_ON, false, true))
        assertEquals(true to false, MirrorGesture.apply(Kind.V_OFF, true, true))
        assertEquals(true to true, MirrorGesture.apply(Kind.NONE, true, true))
    }

    @Test fun limiarMinimo() {
        assertEquals(Kind.NONE, MirrorGesture.classify(51f, 0f, t))
        assertEquals(Kind.NONE, MirrorGesture.classify(0f, -51.9f, t))
        assertEquals(Kind.H_OFF, MirrorGesture.classify(52f, 0f, t))
        assertEquals(Kind.V_ON, MirrorGesture.classify(0f, -52f, t))
        val tr = tracker()
        assertEquals(Kind.NONE, tr.move(530f, 1000f))
        assertFalse(tr.done)
    }

    @Test fun eixoDominanteEDiagonalRejeitada() {
        assertEquals(Kind.H_ON, MirrorGesture.classify(-100f, 60f, t)) // 100 > 1,5 × 60
        assertEquals(Kind.NONE, MirrorGesture.classify(-100f, 70f, t)) // diagonal
        assertEquals(Kind.NONE, MirrorGesture.classify(90f, 90f, t))
        assertEquals(Kind.NONE, MirrorGesture.classify(60f, -90f, t)) // 90 = 1,5 × 60: não é > 
        assertEquals(Kind.V_ON, MirrorGesture.classify(50f, -90f, t))
    }

    @Test fun naoDisparaSeComecouNaLinhaGuia() {
        assertEquals(Kind.NONE, MirrorGesture.classify(0f, 300f, t, startedOnGuide = true))
        assertEquals(Kind.NONE, MirrorGesture.classify(-300f, 0f, t, startedOnGuide = true))
        val tr = tracker(onGuide = true)
        assertEquals(Kind.NONE, tr.move(500f, 1400f))
        assertEquals(Kind.NONE, tr.up(100f, 1000f))
    }

    @Test fun disparaUmaVezPorGesto() {
        val tr = tracker()
        assertEquals(Kind.NONE, tr.move(470f, 1000f))
        assertEquals(Kind.H_ON, tr.move(430f, 1000f)) // cruzou o limiar
        assertEquals(Kind.NONE, tr.move(300f, 1000f)) // não repete
        assertEquals(Kind.NONE, tr.move(500f, 1300f)) // nem muda de eixo
        assertEquals(Kind.NONE, tr.up(900f, 1000f))
        assertEquals(Kind.H_ON, tr.fired)
    }

    @Test fun disparaAoSoltarSeNaoDisparouAntes() {
        val tr = tracker()
        assertEquals(Kind.NONE, tr.move(500f, 1030f))
        assertEquals(Kind.V_OFF, tr.up(505f, 1080f))
    }

    @Test fun segundoDedoCancela() {
        val tr = tracker()
        tr.move(480f, 1000f)
        tr.cancel()
        assertTrue(tr.done)
        assertEquals(Kind.NONE, tr.move(300f, 1000f))
        assertEquals(Kind.NONE, tr.up(200f, 1000f))
    }
}
