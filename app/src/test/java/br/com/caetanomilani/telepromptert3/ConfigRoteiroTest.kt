package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.ConfigRoteiro
import br.com.caetanomilani.telepromptert3.data.OrientationMode
import br.com.caetanomilani.telepromptert3.data.PrompterSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.0: configuração PADRÃO x ajuste individual de cada roteiro. */
class ConfigRoteiroTest {

    /** Simula o app: "padrao" = chaves antigas (t3_prefs) e o mapa = arquivo de ajustes por roteiro. */
    private class Fake(var padrao: PrompterSettings = PrompterSettings()) {
        val mapa = HashMap<String, String>()
        val cfg = ConfigRoteiro(object : ConfigRoteiro.Armazem {
            override fun get(k: String) = mapa[k]
            override fun put(k: String, v: String, now: Boolean) { mapa[k] = v }
            override fun remove(k: String) { mapa.remove(k) }
        }, { padrao }, { s, _ -> padrao = s })
    }

    @Test fun migracaoConfiguracaoAtualViraPadraoENinguemComecaAjustado() {
        val antiga = PrompterSettings(fontSp = 60, speed = 44, mirrorH = false)
        val f = Fake(antiga)
        assertEquals(antiga, f.cfg.efetiva("texto-1"))
        assertEquals(antiga, f.cfg.efetiva("painel:r1"))
        assertFalse(f.cfg.ajustado("texto-1"))
        assertTrue(f.mapa.isEmpty())
    }

    @Test fun ajustarUmRoteiroNaoMudaOsOutrosNemOPadrao() {
        val f = Fake()
        f.cfg.salvar("a", f.cfg.efetiva("a").copy(speed = 70, marginPct = 20))
        assertTrue(f.cfg.ajustado("a"))
        assertEquals(70, f.cfg.efetiva("a").speed)
        assertEquals(PrompterSettings().speed, f.cfg.efetiva("b").speed)
        assertEquals(PrompterSettings(), f.padrao)
    }

    @Test fun mudarOPadraoSoAfetaQuemNuncaFoiAjustado() {
        val f = Fake()
        f.cfg.salvar("ajustado", f.cfg.efetiva("ajustado").copy(fontSp = 30))
        f.cfg.salvar(null, f.cfg.efetiva(null).copy(fontSp = 80, speed = 50)) // muda o PADRÃO
        assertEquals(80, f.cfg.efetiva("novo").fontSp)
        assertEquals(50, f.cfg.efetiva("novo").speed)
        assertEquals(30, f.cfg.efetiva("ajustado").fontSp)
        assertEquals(PrompterSettings().speed, f.cfg.efetiva("ajustado").speed) // guardou a configuração inteira
        assertFalse(f.cfg.ajustado(null))
    }

    @Test fun voltarAoPadraoVoltaASeguirMudancasFuturas() {
        val f = Fake()
        f.cfg.salvar("a", PrompterSettings(fontSp = 30))
        f.cfg.voltarAoPadrao("a")
        assertFalse(f.cfg.ajustado("a"))
        assertEquals(f.padrao, f.cfg.efetiva("a"))
        f.cfg.salvar(null, PrompterSettings(fontSp = 90))
        assertEquals(90, f.cfg.efetiva("a").fontSp)
    }

    @Test fun apagarRoteiroEsqueceOAjuste() {
        val f = Fake()
        f.cfg.salvar("a", PrompterSettings(fontSp = 30))
        f.cfg.esquecer("a")
        assertTrue(f.mapa.isEmpty())
    }

    @Test fun codecIdaEVoltaECamposAusentesOuLixo() {
        val s = PrompterSettings(fontSp = 70, marginPct = 5, speed = 99, mirrorH = false, mirrorV = true, guideOn = false,
            guidePct = 50, countdown = 5, brightnessSystem = false, brightness = 40, orientation = OrientationMode.LANDSCAPE,
            lockOnPlay = false, zoneActive = 90, zoneUpcoming = 50, zoneRead = 30)
        assertEquals(s, ConfigRoteiro.Codec.decode(ConfigRoteiro.Codec.encode(s)))
        assertEquals(PrompterSettings(fontSp = 52), ConfigRoteiro.Codec.decode("""{"fontSp":52}"""))
        assertEquals(96, ConfigRoteiro.Codec.decode("""{"fontSp":500}""")!!.fontSp) // valores fora da faixa são corrigidos
        assertNull(ConfigRoteiro.Codec.decode("{lixo"))
        // ajuste ilegível: o roteiro volta a seguir o padrão em vez de quebrar
        val f = Fake(); f.mapa["a"] = "{lixo"
        assertEquals(f.padrao, f.cfg.efetiva("a"))
    }
}
