package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.MirrorGesture.Kind
import br.com.caetanomilani.telepromptert3.core.OneFingerDrag
import br.com.caetanomilani.telepromptert3.core.OneFingerDrag.Event
import br.com.caetanomilani.telepromptert3.core.OneFingerDrag.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OneFingerDragTest {
    // toque em (500, 1000) no instante 0 ms; touchSlop 10 px; limiar do espelho 52 px; 5000 px de rolagem
    private val max = 5000f
    private fun g(mirrorV: Boolean = false) = OneFingerDrag(500f, 1000f, 0L, 10f, 52f, mirrorV)

    /** Arraste direto (antes de 350 ms) até (x, y): devolve o evento final (ao soltar). */
    private fun direct(dx: Float, dy: Float): Event {
        val d = g()
        var e: Event = Event.None
        for (i in 1..6) {
            val r = d.move(500f + dx * i / 6, 1000f + dy * i / 6, 20L * i, 0f, max)
            if (r != Event.None) e = r
        }
        assertEquals(Mode.DIRECT, d.mode)
        val u = d.up(500f + dx, 1000f + dy, 150L)
        return if (u != Event.None) u else e
    }

    // ---------------- Arraste direto = 4 espelhos direcionais ----------------

    @Test fun arrasteDiretoQuatroEspelhos() {
        assertEquals(Event.Mirror(Kind.H_OFF), direct(120f, 0f))  // → Espelho H normal
        assertEquals(Event.Mirror(Kind.H_ON), direct(-120f, 0f))  // ← Espelho H ligado
        assertEquals(Event.Mirror(Kind.V_OFF), direct(0f, 120f))  // ↓ Espelho V normal
        assertEquals(Event.Mirror(Kind.V_ON), direct(0f, -120f))  // ↑ Espelho V ligado
    }

    @Test fun arrasteDiretoDiagonalOuCurtoNaoFazNada() {
        assertEquals(Event.None, direct(90f, 90f))
        assertEquals(Event.None, direct(0f, 40f)) // abaixo do limiar firme
    }

    @Test fun arrasteDiretoNaoRolaMesmoDepoisDe350ms() {
        val d = g()
        d.move(500f, 950f, 100L, 1000f, max) // saiu do slop antes do tempo: arraste direto
        assertEquals(Mode.DIRECT, d.mode)
        assertEquals(Event.None, d.checkHold(400L, 1000f, max)) // cronômetro atrasado não vira "mover texto"
        // continua sendo arraste direto: vira Espelho V (↑ ligado), nunca rolagem do texto
        assertEquals(Event.Mirror(Kind.V_ON), d.move(500f, 700f, 600L, 1000f, max))
        assertEquals(Event.None, d.move(500f, 400f, 700L, 1000f, max)) // um disparo por gesto
        assertTrue(d.suppressesTap)
    }

    // ---------------- Segurar ~350 ms + arrastar = mover texto ----------------

    @Test fun segurarEArrastarMoveOTexto() {
        val d = g()
        assertEquals(Event.None, d.move(503f, 1004f, 200L, 1000f, max)) // parado (dentro do slop)
        assertEquals(Event.None, d.checkHold(349L, 1000f, max))
        assertEquals(Event.HoldStarted, d.checkHold(350L, 1000f, max)) // vibra + "Mover texto" + pausa
        assertEquals(Mode.HOLD_SCROLL, d.mode)
        // o texto segue o dedo a cada movimento (dedo sobe 100 px → texto sobe 100 px)
        assertEquals(Event.ScrollTo(1100f), d.move(503f, 904f, 400L, 1000f, max))
        assertEquals(Event.ScrollTo(1300f), d.move(503f, 704f, 450L, 1100f, max))
        assertEquals(Event.ScrollTo(800f), d.move(503f, 1204f, 500L, 1300f, max))
        // nunca vira espelho, nem ao soltar longe
        assertEquals(Event.None, d.move(100f, 1204f, 520L, 800f, max).let { if (it is Event.ScrollTo) Event.None else it })
        assertEquals(Event.None, d.up(100f, 1204f, 600L))
    }

    @Test fun cronometroAtrasadoMovimentoTambemCarrega() {
        val d = g()
        // completou 350 ms parado mas o cronômetro não rodou: o 1º movimento para fora do slop já é "mover texto"
        assertEquals(Event.HoldStarted, d.move(500f, 980f, 400L, 1000f, max))
        assertEquals(Mode.HOLD_SCROLL, d.mode)
        // o texto segue o dedo a partir do ponto em que ele ficou parado (1000 → 960 = +40)
        assertEquals(Event.ScrollTo(1040f), d.move(500f, 960f, 420L, 1000f, max))
    }

    @Test fun moverTextoComEspelhoVertical() {
        val d = g(mirrorV = true)
        d.checkHold(350L, 1000f, max)
        // com scaleY = -1, dedo subindo na tela = texto subindo na tela = offset local DIMINUI
        assertEquals(Event.ScrollTo(900f), d.move(500f, 900f, 400L, 1000f, max))
        assertEquals(Event.ScrollTo(1200f), d.move(500f, 1200f, 450L, 900f, max))
        assertEquals(900f, OneFingerDrag.scrollOffset(1000f, -100f, mirrorV = true, maxOffset = max))
        assertEquals(1100f, OneFingerDrag.scrollOffset(1000f, -100f, mirrorV = false, maxOffset = max))
    }

    @Test fun moverTextoLimitadoEntreZeroEMaxOffset() {
        val d = g()
        d.checkHold(350L, 100f, max)
        assertEquals(Event.ScrollTo(0f), d.move(500f, 3000f, 400L, 100f, max))
        assertEquals(Event.ScrollTo(max), d.move(500f, -9000f, 450L, 0f, max))
        assertEquals(0f, OneFingerDrag.scrollOffset(0f, 50f, false, 0f))
        assertEquals(0f, OneFingerDrag.scrollOffset(10f, -50f, false, -5f))
        val e = g(); e.checkHold(350L, 9999f, max) // posição atual acima do limite: base já limitada
        assertEquals(Event.ScrollTo(max), e.move(500f, 1000f, 400L, 9999f, max))
    }

    @Test fun segurarESoltarSemArrastarNaoDisparaToqueNemEspelho() {
        val d = g()
        assertEquals(Event.HoldStarted, d.checkHold(360L, 0f, max))
        assertEquals(Event.None, d.up(504f, 1003f, 700L))
        assertTrue(d.suppressesTap)
        // mesmo se o cronômetro não tiver rodado antes de soltar
        val e = g()
        assertEquals(Event.None, e.up(502f, 1002f, 500L))
        assertTrue(e.suppressesTap)
    }

    @Test fun toqueRapidoContinuaSendoToque() {
        val d = g()
        assertEquals(Event.None, d.move(503f, 1002f, 60L, 0f, max))
        assertEquals(Event.None, d.up(503f, 1002f, 120L))
        assertFalse(d.suppressesTap) // vira Play/Pausa normalmente
        assertEquals(Mode.PENDING, d.mode)
    }

    @Test fun segundoDedoCancela() {
        val d = g()
        d.checkHold(350L, 1000f, max)
        d.cancel()
        assertEquals(Mode.CANCELLED, d.mode)
        assertEquals(Event.None, d.move(500f, 500f, 400L, 1000f, max))
        assertEquals(Event.None, d.up(100f, 500f, 450L))
        val e = g(); e.cancel()
        assertEquals(Event.None, e.checkHold(400L, 0f, max))
        assertEquals(Event.None, e.move(500f, 800f, 100L, 0f, max)) // nem espelho
    }
}
