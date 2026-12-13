package br.com.caetanomilani.telepromptert3.core

import br.com.caetanomilani.telepromptert3.controller.Axes
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.controller.ControllerBinding
import br.com.caetanomilani.telepromptert3.controller.KeyNames
import br.com.caetanomilani.telepromptert3.controller.PrompterAction

/**
 * Conteúdo do Guia (botão "?") — o MESMO na tela inicial e nas Configurações.
 * Texto em português simples; os números vêm das constantes reais do app (não ficam desatualizados).
 */
object AppGuide {

    data class Section(val title: String, val items: List<String>)

    private fun holdSeconds(): String = String.format("%.2f", OneFingerDrag.HOLD_MS / 1000.0).replace('.', ',').trimEnd('0').trimEnd(',')

    /** Nome amigável do botão atual (respeita a calibração feita no app). */
    fun bindingLabel(b: BindingMap, a: PrompterAction): String = when (val x = b[a]) {
        null -> "sem botão definido"
        is ControllerBinding.KeyBinding -> when (x.keyCode) {
            96 -> "gatilho OK"
            97 -> "botão B"
            109 -> "botão Select"
            else -> KeyNames.name(x.keyCode, x.scanCode)
        }
        is ControllerBinding.AxisBinding -> "joystick para " + Axes.directionLabel(x.axis, x.direction).lowercase()
    }

    fun sections(bindings: BindingMap = BindingMap.defaults()): List<Section> = listOf(
        Section(
            "Gestos na tela (em Gravar e na prévia das Configurações)",
            listOf(
                "Toque rápido na tela em Gravar: Play / Pausa. A contagem 3-2-1 só aparece quando o texto parte do início do roteiro; se você pausar no meio e tocar de novo, ele continua na hora. Na prévia das Configurações o toque também testa Play / Pausa.",
                "Arrastar em cima da linha guia: sobe ou desce a linha guia (de " + GuideMath.MIN_PCT + "% a " + GuideMath.MAX_PCT + "% da altura). A posição fica salva.",
                "Arrastar direto fora da linha guia (deslize firme e reto): Espelho horizontal → normal, ← ligado; Espelho vertical ↓ normal, ↑ ligado. Repetir o mesmo deslize não desfaz: só muda quando você desliza no sentido contrário.",
                "Segurar o dedo parado ~" + holdSeconds() + " s fora da linha guia: o celular vibra de leve e aparece \"Mover texto\". Aí arraste para cima ou para baixo e o texto acompanha o dedo até o ponto de leitura desejado (se estava rodando, ele pausa). Segurar e soltar sem arrastar não faz nada.",
                "Pinça com 2 dedos na vertical: aumenta ou diminui o tamanho da letra (" + PinchMath.FONT_MIN + " a " + PinchMath.FONT_MAX + ").",
                "Pinça com 2 dedos na horizontal: afastar deixa o texto mais largo (margem menor); aproximar aumenta a margem (" + PinchMath.MARGIN_MIN + "% a " + PinchMath.MARGIN_MAX + "%).",
                "Um aviso rápido de ~1 s aparece no topo, no centro, confirmando o que mudou (por exemplo \"Letra 52\", \"Margem 12%\", \"Linha guia 34%\", \"Espelho H: Ligado\").",
            ),
        ),
        Section(
            "Configurações e gravação",
            listOf(
                "Engrenagem ⚙ no canto superior esquerdo em Gravar: pausa e abre as Configurações mantendo exatamente o ponto do texto. \"Sair\" (ou o Voltar do celular) volta para a tela de onde você veio: para Gravar, se veio de lá; para a lista, se abriu pela tela inicial.",
                "Nas Configurações, a prévia ao vivo fica em cima e os ajustes embaixo. A barrinha do meio pode ser arrastada para aumentar ou diminuir a prévia (" + SplitMath.MIN_PCT + "% a " + SplitMath.MAX_PCT + "% da tela).",
                "Velocidade: de 1 a 100. Pelo controle ela muda de " + SpeedControl.STEP + " em " + SpeedControl.STEP + " e vira o novo padrão.",
                "Tamanho da letra e margens laterais: deixam a leitura confortável no vidro.",
                "Espelho horizontal (ligado por padrão, para o vidro do T3) e Espelho vertical: invertem só o texto.",
                "Linha guia: liga ou desliga e escolhe a altura da linha de leitura. O texto na linha fica mais forte; o já lido e o ainda não lido ficam mais fracos (ajustável).",
                "Contagem regressiva: sem contagem, 3 s ou 5 s antes de começar a rolar (só ao partir do início).",
                "Brilho da tela, orientação (livre, em pé ou deitado) e travar a rotação durante a gravação. Tudo é salvo sozinho.",
            ),
        ),
        Section(
            "Controle Bluetooth Desview T3",
            listOf(
                "Play / Pausa: " + bindingLabel(bindings, PrompterAction.PLAY_PAUSE) + ". A contagem 3-2-1 segue a mesma regra do toque na tela. Enter, Espaço, centro do direcional e Play/Pausa de mídia também servem, se não estiverem calibrados para outra ação.",
                "Acelerar: " + bindingLabel(bindings, PrompterAction.SPEED_UP) + " · Desacelerar: " + bindingLabel(bindings, PrompterAction.SPEED_DOWN) + ". Segurar repete.",
                "Avançar o texto: " + bindingLabel(bindings, PrompterAction.FORWARD) + " · Voltar o texto: " + bindingLabel(bindings, PrompterAction.BACKWARD) + ".",
                "Voltar ao início: " + bindingLabel(bindings, PrompterAction.RESTART) + ". Toque curto = início do take atual (linhas TAKE, CORTE, CENA ou BLOCO); segurar ou dar dois toques = início do roteiro.",
                "Abrir Configurações: " + bindingLabel(bindings, PrompterAction.TOGGLE_PANEL) + ". Em Gravar ele abre as Configurações; apertando de novo, volta para a gravação.",
                "Se algum botão não responder, use \"Calibrar controle\" na tela inicial ou nas Configurações: toque na ação e aperte o botão desejado. Há também \"Restaurar padrão Desview T3\".",
            ),
        ),
        Section(
            "Roteiros do Painel (nuvem) e roteiros locais",
            listOf(
                "Textos avulsos: \"+ Novo texto\" na tela inicial. Ficam só neste celular e podem ser editados ou excluídos.",
                "Roteiros do Painel: toque em \"Painel (somente leitura)\" na tela inicial e cole uma vez a chave do agente (começa com pa_). Ela fica guardada cifrada no celular e nunca aparece inteira. Use \"Testar conexão\" para conferir.",
                "Para obter a chave: no painel, Configurações → Agente IA → no agente do teleprompter, \"Gerar chave\", escolha o(s) espaço(s) e copie a chave pa_… (ela aparece uma vez só).",
                "Os parceiros (Cuco, Rochinha…) aparecem pelo nome que vem do painel. Se você der um apelido, o apelido tem prioridade; se o painel não informar o nome, aparece \"Espaço 1, 2…\" com o código.",
                "Só aparecem projetos em desenvolvimento: de vídeo, sem aprovação e sem vídeo cru. Projeto aprovado ou que já recebeu o vídeo cru não precisa mais do teleprompter e some da lista.",
                "Para baixar: escolha o parceiro, o projeto e o arquivo teleprompter….txt e toque em \"Baixar\". Ele aparece na seção \"Do painel\" (selo offline) e funciona sem internet — e continua no celular mesmo depois que o projeto sair da lista.",
                "\"Verificar atualizações\" confere se o roteiro mudou no painel; se mudou, aparece \"Atualização disponível\" e o botão \"Atualizar\". Sem internet, o app usa a cópia salva.",
                "O app só LÊ o painel: nada é alterado lá. \"Remover do celular\" apaga só a cópia deste aparelho. Roteiros do painel não são editados no app.",
            ),
        ),
    )
}
