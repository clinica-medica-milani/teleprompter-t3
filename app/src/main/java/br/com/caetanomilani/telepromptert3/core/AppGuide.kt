package br.com.caetanomilani.telepromptert3.core

import br.com.caetanomilani.telepromptert3.controller.Axes
import br.com.caetanomilani.telepromptert3.controller.BindingMap
import br.com.caetanomilani.telepromptert3.controller.ControllerBinding
import br.com.caetanomilani.telepromptert3.controller.KeyNames
import br.com.caetanomilani.telepromptert3.controller.PrompterAction
import br.com.caetanomilani.telepromptert3.painel.BibliotecaLogic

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
                "Cada roteiro tem a SUA configuração (velocidade, letra, margens, espelhos, linha guia, brilho, contagem, orientação). O botão TELEPROMPTER do cartão do roteiro abre a configuração DAQUELE roteiro; o TELEPROMPTER da barra de cima abre a configuração PADRÃO.",
                "Padrão x ajuste: todo roteiro novo (baixado ou criado à mão) nasce seguindo o padrão. Ao ajustar qualquer coisa nele (nas Configurações dele, na pinça, no espelho, na linha guia ou na velocidade pelo controle durante a gravação dele), ele passa a ter configuração própria (selo \"config. própria\") e não muda mais quando o padrão ou outro roteiro muda. Mudar o padrão só afeta os roteiros que nunca foram ajustados (selo \"segue o padrão\"). Nas Configurações do roteiro há \"Voltar ao padrão\".",
                "Velocidade: de 1 a 100. Pelo controle ela muda de " + SpeedControl.STEP + " em " + SpeedControl.STEP + " e fica salva na configuração do roteiro.",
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
                "Voltar ao início: " + bindingLabel(bindings, PrompterAction.RESTART) + ". Toque curto = início do take atual (o parágrafo do VÍDEO, ou as linhas TAKE, CORTE, CENA ou BLOCO); segurar ou dar dois toques = início do roteiro.",
                "Abrir Configurações: " + bindingLabel(bindings, PrompterAction.TOGGLE_PANEL) + ". Em Gravar ele abre as Configurações; apertando de novo, volta para a gravação.",
                "Se algum botão não responder, use \"Calibrar controle\" na tela inicial ou nas Configurações: toque na ação e aperte o botão desejado. Há também \"Restaurar padrão Desview T3\".",
            ),
        ),
        Section(
            "Roteiros do Painel (nuvem) e roteiros locais",
            listOf(
                "Tela inicial: no alto, fixos, os botões CALIBRAR CONTROLE, + NOVO TEXTO e TELEPROMPTER (configuração padrão) e os ícones pequenos ☁ (Roteiros do Painel), 🔧 (Diagnóstico) e ?. Quando chega um roteiro novo no Painel, a nuvem ☁ fica piscando (com o número de novos) até você baixar todos. Embaixo, cada roteiro é uma barra com o nome inteiro (e a equipe): toque nela para abrir — a barra fica amarela, a lista rola sozinha até o roteiro caber inteiro na tela e aparecem os 4 botões GRAVAR e TELEPROMPTER (em cima), EDITAR TEXTO e APAGAR (embaixo). Tocar de novo fecha; abrir outro roteiro fecha o anterior (só um aberto por vez). APAGAR sempre pede confirmação.",
                "Já gravei: dentro da barra aberta, abaixo dos 4 botões, o botão \"Já gravei\" leva o roteiro para a seção cinza \"Gravados\", no fim da lista, com um ✔ verde (validado, já gravei). Ali ele continua podendo ser aberto e usado, e \"Voltar para a lista\" desfaz. Isso fica guardado no celular. Se um roteiro gravado ganhar versão nova no Painel, ele continua em Gravados, mas com o aviso piscando.",
                "Textos à mão: \"+ NOVO TEXTO\" cria um roteiro só neste celular (seção \"Meus textos\"). Roteiros baixados do Painel ficam na seção \"Do Painel\"; EDITAR TEXTO neles muda só a cópia deste celular (selo \"editado\" na barra).",
                "Roteiros do Painel: toque no ícone ☁ (Roteiros do Painel) no alto da tela inicial e cole uma vez a chave do agente (começa com pa_). Ela fica guardada cifrada no celular e nunca aparece inteira. Depois, \"Testar conexão\", \"Trocar chave\" e \"Apagar chave\" ficam na engrenagem ⚙ no alto da tela do Painel (o ⟳ ao lado é só reserva: a lista já se atualiza sozinha).",
                "Para obter a chave: no painel, Configurações → Agente IA → no agente do teleprompter, \"Gerar chave\" e copie a chave pa_… (ela aparece uma vez só).",
                "Lista única: não precisa escolher parceiro nem projeto. Cada roteiro aparece numa linha com o título e a equipe, por exemplo \"Jejum e insulina · Cuco\". Toque no botão colorido BAIXAR da linha e ele funciona sem internet. Essa tela é só para ver a relação e baixar; para gravar, use a tela inicial.",
                "Os que ainda não foram baixados ficam em cima. Depois de baixar, o roteiro desce para baixo da linha cinza \"Baixados\", em cinza e mais discreto; o BAIXAR dele (menor e apagado) baixa de novo. Na tela inicial ele aparece na seção \"Do Painel\" com os 4 botões.",
                "Roteiro atualizado: se o texto mudar no Painel depois que você baixou, ele volta para cima com um aviso piscando \"" + BibliotecaLogic.AVISO + "\". O aviso aparece também na tela inicial (logo abaixo da barra do roteiro, mesmo fechada), nas Configurações e em Gravar (com o texto parado). Abra a barra e toque em \"Baixar nova versão\".",
                "Atualização automática: você nunca precisa tocar para atualizar. O app confere o Painel sozinho ao abrir, ao voltar para a frente, a cada 2 minutos com a tela aberta e a cada 15 minutos em segundo plano, mesmo com o app fechado (com internet). Quando o Painel ligar o aviso imediato, o celular fica sabendo na hora.",
                "Notificações: o app avisa \"Roteiro novo: título · equipe\" (tocar abre a tela do Painel para baixar) e \"Roteiro atualizado: título · equipe\". Na primeira vez, o app explica e o Android pede a sua permissão; se você não permitir, os avisos continuam dentro do app (a nuvem piscando e o aviso na barra). Com \"Remover animações\" ligado no Android, os avisos ficam parados em vez de piscar.",
                "Quando o projeto é aprovado ou apagado no Painel, o roteiro sai da biblioteca e, na atualização automática seguinte, some também do celular: das listas, de Baixados e de Gravados (a cópia baixada é apagada, junto com a configuração dela), para não ficar roteiro velho. Sem internet, nada é apagado e o app usa as cópias salvas.",
                "Formato do roteiro: as partes STORY, CHAMADO, VÍDEO e STORY DA NOITE aparecem como títulos pequenos (roteiros com os nomes antigos PRÉ-VÍDEO e PÓS-VÍDEO também abrem, já com os nomes novos) e cada CORTE como uma faixa \"" + RoteiroFormato.CORTE_ROTULO + "\". No VÍDEO, cada parágrafo (take) aparece com o // no fim, e o parágrafo seguinte começa logo na linha de baixo. Parte ainda sem texto (só \"-\") aparece com um traço \"—\" e o texto simplesmente passa por ela. O botão B (toque curto) volta ao início do take, da parte ou do corte atual. Textos no formato antigo abrem como sempre.",
                "O app só LÊ o painel: nada é alterado lá. APAGAR num roteiro do Painel tira só a cópia deste aparelho, e EDITAR TEXTO muda só essa cópia.",
            ),
        ),
    )
}
