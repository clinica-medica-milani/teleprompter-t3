package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.core.PlaybackLogic
import br.com.caetanomilani.telepromptert3.core.ScreenNav
import br.com.caetanomilani.telepromptert3.core.ScreenNav.Exit
import br.com.caetanomilani.telepromptert3.core.ScreenNav.Origin
import br.com.caetanomilani.telepromptert3.core.ScreenNav.Screen
import br.com.caetanomilani.telepromptert3.core.ScreenNav.SelectAction
import br.com.caetanomilani.telepromptert3.core.ScreenNav.State
import br.com.caetanomilani.telepromptert3.core.ScreenNav.TapAction
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenNavTest {
    private val record = ScreenNav.initial(openSettings = false)
    private val fromHome = ScreenNav.initial(openSettings = true)

    @Test fun estadosIniciais() {
        assertEquals(State(Screen.RECORD, Origin.RECORD), record)
        assertEquals(State(Screen.SETTINGS, Origin.HOME), fromHome)
    }

    @Test fun gravarAbreConfiguracoesESairVoltaParaGravar() {
        val s = ScreenNav.openSettings(record)
        assertEquals(State(Screen.SETTINGS, Origin.RECORD), s)
        assertEquals(Exit.GoTo(record), ScreenNav.exit(s))
        assertEquals(Exit.GoTo(record), ScreenNav.back(s)) // Voltar do Android igual ao Sair
        // e dá para repetir o ciclo quantas vezes quiser
        val again = ScreenNav.openSettings((ScreenNav.exit(s) as Exit.GoTo).state)
        assertEquals(s, again)
    }

    @Test fun origemInicialSairEVoltarFecham() {
        assertEquals(Exit.Finish, ScreenNav.exit(fromHome))
        assertEquals(Exit.Finish, ScreenNav.back(fromHome))
        assertEquals(fromHome, ScreenNav.openSettings(fromHome)) // já está nas Configurações
    }

    @Test fun emGravarSairFechaEVoltarDoAndroidEIgnorado() {
        assertEquals(Exit.Finish, ScreenNav.exit(record))
        assertEquals(Exit.Stay, ScreenNav.back(record))
    }

    @Test fun toqueEmGravarEPlayPausa() {
        assertEquals(TapAction.PLAY_PAUSE, ScreenNav.tap(record))
        assertEquals(TapAction.PLAY_PAUSE, ScreenNav.tap(ScreenNav.openSettings(record)))
        assertEquals(TapAction.PLAY_PAUSE, ScreenNav.tap(fromHome))
        // mesma regra do OK: 3-2-1 só saindo do topo; retomar no meio é na hora
        assertEquals(PlaybackLogic.Next.START_COUNTDOWN, PlaybackLogic.onPlayPause(PlaybackLogic.State.PAUSED, 0f, 3))
        assertEquals(PlaybackLogic.Next.START_NOW, PlaybackLogic.onPlayPause(PlaybackLogic.State.PAUSED, 800f, 3))
        assertEquals(PlaybackLogic.Next.PAUSE, PlaybackLogic.onPlayPause(PlaybackLogic.State.PLAYING, 800f, 3))
    }

    @Test fun botaoSelect() {
        assertEquals(SelectAction.OPEN_SETTINGS, ScreenNav.select(record))
        assertEquals(SelectAction.BACK_TO_RECORD, ScreenNav.select(ScreenNav.openSettings(record)))
        assertEquals(SelectAction.STATUS_HUD, ScreenNav.select(fromHome))
    }

    @Test fun rotuloDoBotaoDeBaixoCoerenteComAOrigem() {
        assertEquals("Voltar à gravação", ScreenNav.bottomExitLabel(ScreenNav.openSettings(record)))
        assertEquals("Voltar à lista", ScreenNav.bottomExitLabel(fromHome))
    }
}
