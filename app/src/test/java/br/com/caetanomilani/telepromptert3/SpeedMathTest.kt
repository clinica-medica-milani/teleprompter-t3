package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.SpeedMath
import br.com.caetanomilani.telepromptert3.data.PrompterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedMathTest {
    @Test fun extremosEMonotonia() {
        assertEquals(SpeedMath.MIN_DPS, SpeedMath.dpPerSecond(1), 0.001f)
        assertEquals(SpeedMath.MAX_DPS, SpeedMath.dpPerSecond(100), 0.001f)
        assertEquals(SpeedMath.MIN_DPS, SpeedMath.dpPerSecond(-5), 0.001f)
        for (l in 2..100) assertTrue(SpeedMath.dpPerSecond(l) > SpeedMath.dpPerSecond(l - 1))
    }

    @Test fun mesmaVelocidadeEm60e120Hz() {
        val px = 100f
        var a = 0f; repeat(60) { a = SpeedMath.advance(a, px, 1f / 60f, 10_000f) }
        var b = 0f; repeat(120) { b = SpeedMath.advance(b, px, 1f / 120f, 10_000f) }
        assertEquals(100f, a, 0.01f)
        assertEquals(a, b, 0.01f)
    }

    @Test fun limitesDeAvancoEPulo() {
        assertEquals(10f, SpeedMath.advance(0f, 100f, 5f, 1000f), 0.001f) // dt limitado a 0,1 s
        assertEquals(1000f, SpeedMath.advance(995f, 100f, 0.1f, 1000f), 0.001f)
        assertEquals(0f, SpeedMath.jump(50f, -120f, 1000f), 0.001f)
        assertEquals(1000f, SpeedMath.jump(950f, 120f, 1000f), 0.001f)
    }

    @Test fun progresso() {
        assertEquals(0f, SpeedMath.progress(10f, 0f), 0f)
        assertEquals(0.5f, SpeedMath.progress(50f, 100f), 0.0001f)
        assertEquals(1f, SpeedMath.progress(150f, 100f), 0.0001f)
    }

    @Test fun nivelDeVelocidade() {
        assertEquals(100, SpeedMath.nextLevel(99, 2))
        assertEquals(1, SpeedMath.nextLevel(2, -2))
        assertEquals(32, SpeedMath.nextLevel(30, 2))
    }

    @Test fun ajustesFicamNasFaixas() {
        val s = PrompterSettings(fontSp = 200, marginPct = 50, speed = 0, guidePct = 5, countdown = 4, brightness = 1).sanitized()
        assertEquals(96, s.fontSp); assertEquals(35, s.marginPct); assertEquals(1, s.speed)
        assertEquals(15, s.guidePct); assertEquals(3, s.countdown); assertEquals(10, s.brightness)
        val d = PrompterSettings()
        assertTrue(d.mirrorH); assertTrue(!d.mirrorV); assertEquals(3, d.countdown); assertTrue(d.lockOnPlay)
    }
}
