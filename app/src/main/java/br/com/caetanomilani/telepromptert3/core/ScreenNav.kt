package br.com.caetanomilani.telepromptert3.core

/**
 * Navegação pura (sem Android) entre Gravar e Configurações DENTRO da mesma tela de teleprompter:
 * o roteiro e a posição do texto nunca são recriados.
 *  - Veio da tela inicial pelo botão "Configurações" → Sair/Voltar fecha e volta à tela inicial.
 *  - Veio de Gravar (engrenagem ⚙ ou Select) → Sair/Voltar volta para Gravar, mesmo ponto, pausado.
 *  - Em Gravar, toque simples na tela = Play/Pausa (mesma regra do OK do controle).
 */
object ScreenNav {
    enum class Screen { RECORD, SETTINGS }
    /** De onde a tela de Configurações foi aberta. */
    enum class Origin { HOME, RECORD }

    data class State(val screen: Screen, val origin: Origin)

    /** Resultado de Sair / Voltar: trocar de tela (mesma Activity) ou fechar para a tela inicial. */
    sealed class Exit {
        data class GoTo(val state: State) : Exit()
        object Finish : Exit()
        /** Ignorar (ex.: Voltar do Android em Gravar, para não sair sem querer no meio da gravação). */
        object Stay : Exit()
    }

    enum class TapAction { PLAY_PAUSE }
    enum class SelectAction { OPEN_SETTINGS, BACK_TO_RECORD, STATUS_HUD }

    fun initial(openSettings: Boolean): State =
        if (openSettings) State(Screen.SETTINGS, Origin.HOME) else State(Screen.RECORD, Origin.RECORD)

    /** Engrenagem ⚙ (ou Select) em Gravar: abre Configurações lembrando que veio de Gravar. */
    fun openSettings(s: State): State =
        if (s.screen == Screen.RECORD) State(Screen.SETTINGS, Origin.RECORD) else s

    /** Botão "Sair" (barra das Configurações, botão de baixo, ou "Sair" de Gravar). */
    fun exit(s: State): Exit = when {
        s.screen == Screen.SETTINGS && s.origin == Origin.RECORD -> Exit.GoTo(State(Screen.RECORD, Origin.RECORD))
        else -> Exit.Finish
    }

    /** Voltar do Android: nas Configurações = Sair; em Gravar é ignorado (como antes). */
    fun back(s: State): Exit = if (s.screen == Screen.SETTINGS) exit(s) else Exit.Stay

    /** Toque simples no texto: Play/Pausa em Gravar e na prévia das Configurações. */
    @Suppress("UNUSED_PARAMETER")
    fun tap(s: State): TapAction = TapAction.PLAY_PAUSE

    /** Botão Select do controle. */
    fun select(s: State): SelectAction = when {
        s.screen == Screen.RECORD -> SelectAction.OPEN_SETTINGS
        s.origin == Origin.RECORD -> SelectAction.BACK_TO_RECORD
        else -> SelectAction.STATUS_HUD
    }

    /** Rótulo do botão de baixo das Configurações, coerente com a origem. */
    fun bottomExitLabel(s: State): String = if (s.origin == Origin.RECORD) "Voltar à gravação" else "Voltar à lista"
}
