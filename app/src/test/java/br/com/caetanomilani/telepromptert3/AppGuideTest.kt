package br.com.caetanomilani.telepromptert3

import br.com.caetanomilani.telepromptert3.controller.Axes
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.controller.ControllerBinding
import br.com.caetanomilani.telepromptert3.controller.PrompterAction
import br.com.caetanomilani.telepromptert3.core.AppGuide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGuideTest {
    private val sections = AppGuide.sections()
    private fun all(): String = sections.joinToString("\n") { it.title + "\n" + it.items.joinToString("\n") }
    private fun section(prefix: String) = sections.single { it.title.startsWith(prefix) }

    @Test fun quatroSecoesNaOrdemComItens() {
        assertEquals(
            listOf("Gestos na tela", "Configurações e gravação", "Controle Bluetooth Desview T3", "Roteiros do Painel"),
            sections.map { s -> listOf("Gestos na tela", "Configurações e gravação", "Controle Bluetooth Desview T3", "Roteiros do Painel").first { s.title.startsWith(it) } }
        )
        sections.forEach { s ->
            assertTrue(s.title, s.items.size >= 4)
            s.items.forEach { assertTrue(it.isNotBlank()); assertFalse("sem marcador duplicado: $it", it.startsWith("•")) }
        }
    }

    @Test fun gestosDaV034Descritos() {
        val g = section("Gestos na tela").items.joinToString("\n")
        assertTrue(g.contains("Toque rápido na tela em Gravar: Play / Pausa"))
        assertTrue(g.contains("3-2-1"))
        assertTrue(g.contains("de 5% a 95%")) // faixa real da linha guia
        assertTrue(g.contains("Espelho horizontal → normal, ← ligado"))
        assertTrue(g.contains("Espelho vertical ↓ normal, ↑ ligado"))
        assertTrue(g.contains("~0,35 s")) // OneFingerDrag.HOLD_MS = 350
        assertTrue(g.contains("\"Mover texto\""))
        assertTrue(g.contains("vibra"))
        assertTrue(g.contains("Pinça com 2 dedos na vertical") && g.contains("(24 a 96)"))
        assertTrue(g.contains("Pinça com 2 dedos na horizontal") && g.contains("(0% a 35%)"))
    }

    @Test fun configuracoesEGravacao() {
        val c = section("Configurações e gravação").items.joinToString("\n")
        assertTrue(c.contains("Engrenagem ⚙ no canto superior esquerdo"))
        assertTrue(c.contains("volta para a tela de onde você veio"))
        assertTrue(c.contains("(30% a 70% da tela)")) // divisória real
        listOf("Velocidade", "Tamanho da letra", "margens", "Espelho horizontal", "Espelho vertical", "Linha guia", "Contagem regressiva")
            .forEach { assertTrue(it, c.contains(it)) }
        assertTrue(c.contains("de 2 em 2")) // SpeedControl.STEP
    }

    @Test fun controleComMapeamentoRealPadrao() {
        val k = section("Controle Bluetooth Desview T3").items.joinToString("\n")
        assertTrue(k.contains("Play / Pausa: gatilho OK"))
        assertTrue(k.contains("Acelerar: joystick para cima"))
        assertTrue(k.contains("Desacelerar: joystick para baixo"))
        assertTrue(k.contains("Avançar o texto: joystick para direita"))
        assertTrue(k.contains("Voltar o texto: joystick para esquerda"))
        assertTrue(k.contains("Voltar ao início: botão B"))
        assertTrue(k.contains("Abrir Configurações: botão Select"))
        assertTrue(k.contains("Calibrar controle"))
    }

    @Test fun controleRespeitaCalibracao() {
        val m = BindingMap.defaults()
        m.assign(PrompterAction.PLAY_PAUSE, ControllerBinding.AxisBinding(Axes.AXIS_HAT_Y, 1))
        assertEquals("joystick para baixo", AppGuide.bindingLabel(m, PrompterAction.PLAY_PAUSE))
        assertEquals("botão Select", AppGuide.bindingLabel(BindingMap.defaults(), PrompterAction.TOGGLE_PANEL))
    }

    @Test fun painelELocais() {
        val p = section("Roteiros do Painel").items.joinToString("\n")
        listOf("+ NOVO TEXTO", "ícone ☁", "CALIBRAR CONTROLE", "GRAVAR", "TELEPROMPTER", "EDITAR TEXTO", "APAGAR", "pede confirmação", "Meus textos", "selo \"editado\"", "barra fica amarela", "só um aberto por vez", "pa_", "Testar conexão", "Trocar chave", "Apagar chave", "Gerar chave",
            "Lista única", "Jejum e insulina · Cuco", "botão colorido BAIXAR", "\"Baixados\"", "baixa de novo", "nuvem ☁ fica piscando", "✔ verde", "só reserva", "engrenagem ⚙", "Já gravei", "\"Gravados\"", "Voltar para a lista", "nome inteiro", "rola sozinha", "\"Do Painel\"",
            "Roteiro atualizado no Painel — o baixado está velho, baixe a nova versão", "Baixar nova versão", "Gravar",
            "Notificações", "Roteiro novo", "nunca precisa tocar para atualizar", "15 minutos", "mesmo com o app fechado", "aviso imediato",
            "some também do celular", "Gravados", "Remover animações", "Sem internet, nada é apagado",
            "STORY", "CHAMADO", "VÍDEO", "STORY DA NOITE", "nomes antigos PRÉ-VÍDEO e PÓS-VÍDEO", "CORTE", "com o // no fim", "logo na linha de baixo", "\"-\"", "formato antigo",
            "só LÊ")
            .forEach { assertTrue(it, p.contains(it)) }
    }

    @Test fun padraoEAjustePorRoteiro() {
        val c = section("Configurações e gravação").items.joinToString("\n")
        listOf("configuração DAQUELE roteiro", "configuração PADRÃO", "nasce seguindo o padrão", "config. própria",
            "segue o padrão", "Voltar ao padrão", "só afeta os roteiros que nunca foram ajustados")
            .forEach { assertTrue(it, c.contains(it)) }
    }

    @Test fun guiaNaoFalaDoFluxoAntigoDeParceiros() {
        val t = all()
        listOf("apelido", "Abrir projetos", "projetos em desenvolvimento", "teleprompter….txt", "Remover do celular", "não são editados", "vira o novo padrão", "\"Take 1\"", "não aparece", "fora do Painel", "1 hora", "Verificar atualizações", "ícone ⬇")
            .forEach { assertFalse(it, t.contains(it)) }
    }

    @Test fun guiaNaoFalaDeRecursosRemovidos() {
        val t = all()
        assertFalse(t.contains("15% a 60%"))
        assertFalse(t.contains("Fechar ✕")) // painel por cima de Gravar (removido na v0.3.3)
    }
}
