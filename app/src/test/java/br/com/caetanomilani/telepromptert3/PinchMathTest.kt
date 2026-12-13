package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.GuideMath
import br.com.caetanomilani.telepromptert3.core.PinchMath
import br.com.caetanomilani.telepromptert3.core.PinchMath.Axis
import br.com.caetanomilani.telepromptert3.core.SplitMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinchMathTest {
    // 1 px = 1 dp nos testes: trava 14, 5 px por sp, 7 px por ponto de margem
    private fun session(font: Int = 48, margin: Int = 10, sx: Float = 300f, sy: Float = 300f) =
        PinchMath.Session(font, margin, sx, sy, lockPx = 14f, pxPerSp = 5f, pxPerPct = 7f)

    @Test fun classificaEixoPelaRazao() {
        assertEquals(Axis.NONE, PinchMath.classify(5f, 8f, 14f))
        assertEquals(Axis.VERTICAL, PinchMath.classify(3f, 20f, 14f))
        assertEquals(Axis.VERTICAL, PinchMath.classify(-4f, -30f, 14f))
        assertEquals(Axis.HORIZONTAL, PinchMath.classify(25f, 10f, 14f))
        assertEquals(Axis.HORIZONTAL, PinchMath.classify(-40f, 5f, 14f))
    }

    @Test fun verticalAfastarAumentaLetra() {
        val s = session()
        s.update(300f, 320f) // trava vertical
        assertEquals(Axis.VERTICAL, s.axis)
        assertTrue(s.update(300f, 370f)) // +50 px = +10 sp
        assertEquals(58, s.font)
        assertEquals(10, s.margin)
    }

    @Test fun verticalAproximarDiminuiLetra() {
        val s = session()
        s.update(300f, 280f)
        s.update(300f, 230f) // -50 px
        assertEquals(38, s.font)
    }

    @Test fun horizontalAfastarDiminuiMargem() {
        val s = session(margin = 20)
        s.update(320f, 300f)
        assertEquals(Axis.HORIZONTAL, s.axis)
        s.update(390f, 300f) // +70 px = -10 pontos
        assertEquals(10, s.margin)
        assertEquals(48, s.font)
    }

    @Test fun horizontalAproximarAumentaMargem() {
        val s = session(margin = 5)
        s.update(280f, 300f)
        s.update(210f, 300f) // -70 px = +10 pontos
        assertEquals(15, s.margin)
    }

    @Test fun limitesDaLetraEDaMargem() {
        val up = session(font = 90); up.update(300f, 320f); up.update(300f, 2000f)
        assertEquals(96, up.font)
        val down = session(font = 30); down.update(300f, 280f); down.update(300f, -2000f)
        assertEquals(24, down.font)
        val wide = session(margin = 3); wide.update(320f, 300f); wide.update(2000f, 300f)
        assertEquals(0, wide.margin)
        val narrow = session(margin = 30); narrow.update(280f, 300f); narrow.update(-2000f, 300f)
        assertEquals(35, narrow.margin)
        assertEquals(96, PinchMath.applyFont(48, 99999f, 5f))
        assertEquals(24, PinchMath.applyFont(48, -99999f, 5f))
        assertEquals(0, PinchMath.applyMargin(10, 99999f, 7f))
        assertEquals(35, PinchMath.applyMargin(10, -99999f, 7f))
    }

    @Test fun travaNaoMudaNoMeioDaPinca() {
        val s = session()
        s.update(300f, 320f) // trava vertical
        // agora os dedos andam muito na horizontal: margem NÃO muda, continua vertical
        s.update(800f, 330f)
        assertEquals(Axis.VERTICAL, s.axis)
        assertEquals(10, s.margin)
        assertEquals(50, s.font) // +10 px desde a trava = +2 sp

        val h = session()
        h.update(320f, 300f) // trava horizontal
        h.update(330f, 900f)
        assertEquals(Axis.HORIZONTAL, h.axis)
        assertEquals(48, h.font)
    }

    @Test fun abaixoDoLimiarNaoMudaNada() {
        val s = session()
        assertFalse(s.update(305f, 309f))
        assertEquals(Axis.NONE, s.axis)
        assertEquals(48, s.font); assertEquals(10, s.margin)
    }

    @Test fun semPuloAoTravar() {
        val s = session()
        assertFalse(s.update(300f, 330f)) // travou com 30 px, mas a letra só muda a partir daqui
        assertEquals(48, s.font)
    }

    @Test fun arrasteDaLinhaGuiaLimites15a60() {
        assertEquals(15, GuideMath.pctFromY(0f, 2000f))
        assertEquals(60, GuideMath.pctFromY(2000f, 2000f))
        assertEquals(42, GuideMath.pctFromY(840f, 2000f))
        assertEquals(15, GuideMath.clampPct(3))
        assertEquals(60, GuideMath.clampPct(99))
    }

    @Test fun divisoriaPadrao60ELimites30a70() {
        assertEquals(60, SplitMath.DEFAULT_PCT)
        assertEquals(30, SplitMath.clampPct(10))
        assertEquals(70, SplitMath.clampPct(95))
        assertEquals(50, SplitMath.clampPct(50))
        assertEquals(50, SplitMath.fromDrag(60, -100f, 1000f))
        assertEquals(70, SplitMath.fromDrag(60, 500f, 1000f))
        assertEquals(30, SplitMath.fromDrag(60, -900f, 1000f))
        assertEquals(60, SplitMath.fromDrag(60, 50f, 0f))
    }
}
