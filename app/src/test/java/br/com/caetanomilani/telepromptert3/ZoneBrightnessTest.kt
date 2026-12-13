package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.ZoneBrightness
import br.com.caetanomilani.telepromptert3.data.PrompterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoneBrightnessTest {
    @Test fun padroesDoDrCaetano() {
        val s = PrompterSettings()
        assertEquals(100, s.zoneActive); assertEquals(55, s.zoneUpcoming); assertEquals(30, s.zoneRead)
        assertEquals(s, s.sanitized())
    }

    @Test fun clampingDosTresBrilhos() {
        val s = PrompterSettings(zoneActive = 5, zoneUpcoming = 0, zoneRead = -3).sanitized()
        assertEquals(40, s.zoneActive); assertEquals(15, s.zoneUpcoming); assertEquals(10, s.zoneRead)
        val t = PrompterSettings(zoneActive = 250, zoneUpcoming = 101, zoneRead = 999).sanitized()
        assertEquals(100, t.zoneActive); assertEquals(100, t.zoneUpcoming); assertEquals(100, t.zoneRead)
    }

    @Test fun alfaDaPorcentagem() {
        assertEquals(255, ZoneBrightness.alpha(100)); assertEquals(0, ZoneBrightness.alpha(0))
        assertEquals(140, ZoneBrightness.alpha(55)); assertEquals(77, ZoneBrightness.alpha(30))
        assertEquals(255, ZoneBrightness.alpha(150))
    }

    @Test fun faixasEmRelacaoALinhaGuia() {
        val gy = 700f; val lh = 100f
        assertEquals(100f, ZoneBrightness.pctAt(gy, gy, lh, 100, 55, 30), 0.01f)
        assertEquals(100f, ZoneBrightness.pctAt(gy + 110f, gy, lh, 100, 55, 30), 0.01f) // linha sendo lida, logo abaixo da guia
        assertEquals(30f, ZoneBrightness.pctAt(gy - 300f, gy, lh, 100, 55, 30), 0.01f)  // já lido (acima)
        assertEquals(55f, ZoneBrightness.pctAt(gy + 400f, gy, lh, 100, 55, 30), 0.01f)  // ainda não lido (abaixo)
        val mid = ZoneBrightness.pctAt(gy - 60f - 17.5f, gy, lh, 100, 55, 30)            // meio da transição suave
        assertTrue(mid > 30f && mid < 100f)
        val b = ZoneBrightness.band(gy, lh)
        assertEquals(1.8f * lh, b.activeBottom - b.activeTop, 0.01f)
    }

    @Test fun paradasDoGradienteCrescentesEDentroDe0a1() {
        for (gy in listOf(-50f, 0f, 30f, 700f, 1990f, 2500f)) {
            val (pos, alphas) = ZoneBrightness.gradientStops(2000f, gy, 120f, 100, 55, 30)
            assertEquals(pos.size, alphas.size)
            for (i in pos.indices) assertTrue(pos[i] in 0f..1f)
            for (i in 1 until pos.size) assertTrue(pos[i] >= pos[i - 1])
        }
        val (_, a) = ZoneBrightness.gradientStops(2000f, 700f, 120f, 100, 55, 30)
        assertEquals(77, a.first()); assertEquals(255, a[2]); assertEquals(140, a.last())
    }

    @Test fun neutroQuandoTudoEm100() {
        assertTrue(ZoneBrightness.isNeutral(100, 100, 100))
        assertFalse(ZoneBrightness.isNeutral(100, 55, 30))
    }
}
