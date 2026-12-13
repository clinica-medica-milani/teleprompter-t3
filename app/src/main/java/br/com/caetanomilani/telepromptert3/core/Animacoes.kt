package br.com.caetanomilani.telepromptert3.core

/**
 * Respeita "Remover animações" do Android (acessibilidade / opções do desenvolvedor), que zera a escala de
 * animação do sistema (Settings.Global.ANIMATOR_DURATION_SCALE = 0). Sem animação = aviso estático.
 */
object Animacoes {
    fun ligadas(animatorDurationScale: Float?): Boolean = animatorDurationScale == null || animatorDurationScale > 0f
}
