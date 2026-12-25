# Teleprompter T3

App Android de Teleprompter dedicado para o **Desview T3** (celular com tela AMOLED 120 Hz atrás do vidro + controle remoto Bluetooth HID original da Desview).

Feito sob medida para o Dr. Caetano Milani, substituindo o app oficial (com anúncios, tela que apaga e ajustes travados).

## Novidades da v0.4.3 (atualização sempre automática, roteiro novo com ☁ piscando, push, BAIXAR e ✔ nos Gravados)

- **Atualização automática:** consulta o Painel ao abrir, ao voltar para a frente (`repeatOnLifecycle(RESUMED)`), a cada 2 min com a tela inicial/do Painel aberta e a cada **15 min** em segundo plano (WorkManager, antes 1 h; `ExistingPeriodicWorkPolicy.UPDATE`). Mínimo de 30 s entre consultas (`painel/Sincronia`). Uma consulta por vez (`Painel.consultarENotificar`), e as telas recarregam por `Painel.mudou`. O "Verificar atualizações" saiu; o ⟳ ficou como reserva.
- **Roteiro novo:** notificação "Roteiro novo" (toque abre a tela do Painel) e ☁ piscando com o número de novos (`BibliotecaLogic.novosParaBaixar`); para quando todos estão baixados.
- **Push (FCM por tópico):** a configuração vem do Painel em `GET teleprompter` → `push` (`painel/PushConfig`). Nada vai no APK: o Firebase é iniciado à mão (`T3App`/`PainelPush`, `FirebaseInitProvider` removido, auto-init desligado). Inscrições pelo `PushLogic.plano`. `T3PushService` relê a lista ao receber o push. Sem `push`, o app funciona só com as consultas. O app continua só com GET no Painel.
- **Roteiro que saiu do Painel:** na consulta seguinte, a cópia é apagada do celular (`applyRemote` → `removidos`), junto com a configuração própria, a marca de Gravado e a notificação. Acabou o estado "fora do Painel".
- **Tela do Painel:** botão-arte **BAIXAR** (`btn_baixar.webp`, 2:1). Em Baixados ele aparece menor e em cinza (`ArtButton(discreto = true)`). O menu ⚙ mostra se o aviso imediato está ligado.
- **Gravados:** ✔ verde ("validado, já gravei") na barra.
- Guia "?" atualizado. 165 testes JVM (novos: push, sincronia, novos, saíram).

## Novidades da v0.4.2 (Já gravei, nome inteiro, rolagem até o roteiro aberto e tela do Painel enxuta)

- **Tela principal:** barra com o nome inteiro (sem reticências) · equipe; ao abrir, a lista rola até o roteiro caber inteiro (`BringIntoViewRequester`); em paisagem a barra superior virou uma linha só e a grade do roteiro aberto tem 240 dp.
- **Já gravei / Gravados:** botão de texto abaixo da grade 2x2; seção cinza "Gravados" no fim (mais recente primeiro), com "Voltar para a lista". Estado em `SharedPreferences` `t3_gravados` (id → quando); lógica pura em `core/Indice` (`IndiceTest`). Gravado com versão nova no Painel **continua em Gravados**, com o aviso piscando.
- **Tela do Painel:** letra menor, uma linha por roteiro (nome inteiro · equipe) + ícone ⬇ (baixar / baixar de novo / nova versão); Baixados em cinza e menores; sem Gravar. Engrenagem ⚙ com menu Testar conexão / Trocar chave / Apagar chave (confirmação); ⟳ atualiza; sem chave, o campo aparece direto.
- Guia "?" atualizado. 159 testes JVM.

## Novidades da v0.4.1 (// visível nos takes e índice com barras retráteis)

- **Texto rolando** (`core/RoteiroFormato`): no VÍDEO cada parágrafo sai como escrito, com o `//` visível no fim, e o seguinte começa na linha de baixo (sem linha em branco). Removidos o rótulo "Take N" (`rotuloTake`, `Tipo.TAKE` e o span em `PrompterView`). O começo de cada parágrafo continua em `inicios` (botão B / `TakeNav`). Títulos, CORTE, "-" e formato antigo iguais.
- **Índice da tela principal:** cada roteiro é uma barra retrátil (título · equipe + selos "fora do Painel"/"editado"; aviso piscando compacto logo abaixo, mesmo fechada). Aberta = barra amarela + detalhes + grade 2x2 de artes. Só uma aberta por vez (`core/Acordeao`, testado em `AcordeaoTest`). Semântica: `stateDescription` aberto/fechado + ações expand/collapse.
- Guia "?" atualizado. 155 testes JVM.

## Novidades da v0.4.0 (biblioteca central de roteiros, tela inicial com artes e configuração por roteiro)

- **Painel (biblioteca central, PR #89 do Painel):** só `GET teleprompter` (`{"roteiros":[{id, titulo, projeto, numero, espacoId, espacoNome, clienteId, clienteNome, versao, atualizadoEm, tamanho}]}`) e `GET teleprompter/<id>` (`{id, titulo, espacoNome, clienteNome, versao, atualizadoEm, tamanho, texto}`; id = 24 hex; fora da chave = 404; sem chave = 401). Parser tolerante (`roteiros`/`itens`/array puro, campos ausentes). Removidos espaços, projetos, apelidos, `ProjetoFiltro`, `GET eu`/`projetos` e o download por Range.
- **Lista única** `"<titulo> · <espacoNome>"` (tela ☁): desatualizados e não baixados em cima; **"Baixados"** abaixo da linha cinza. `versao` baixada guardada; versão nova no Painel → aviso piscando acessível (`ui/UpdateWarning`, estático com "Remover animações") na lista, no cartão, em Gravar (parado) e nas Configurações. Saiu do Painel → cópia fica ("não está mais no Painel"). Lógica pura em `BibliotecaLogic`.
- **Notificações** sem Firebase: `RoteirosWorker` (WorkManager, 1 h, com rede) + consulta ao abrir o app; "Roteiro atualizado: título · equipe" e "Roteiro novo: …", sem repetir; `POST_NOTIFICATIONS` pedido com explicação antes (Android 13+).
- **Formato do Painel** (`core/RoteiroFormato`, mesma comparação de títulos do `tpValidar` do Painel): STORY/CHAMADO/VÍDEO/STORY DA NOITE como rótulos discretos (os nomes antigos PRÉ-VÍDEO/PÓS-VÍDEO continuam aceitos e aparecem com o nome novo), CORTE como faixa centralizada, takes `//` → rótulo "Take N" + linha em branco (o `//` não aparece), `-` → "—". B volta ao take/seção/corte. Formato antigo inalterado.
- **Tela inicial:** barra fixa com artes CALIBRAR CONTROLE · + NOVO TEXTO · TELEPROMPTER (padrão) + ícones ☁ Painel, 🔧 Diagnóstico, ?; cartões com grade 2x2 GRAVAR · TELEPROMPTER / EDITAR TEXTO · APAGAR (artes WebP 540×360 em `res/drawable-nodpi`, ≥ 48 dp, contentDescription).
- **Configuração por roteiro** (`core/ConfigRoteiro`): padrão = chaves de sempre (migração automática); ajuste = JSON por id; só quem nunca foi ajustado segue o padrão; "Voltar ao padrão". EDITAR TEXTO em cópia do Painel muda só o celular.
- 150 testes JVM.

## Novidades da v0.3.6 (parceiros pelo nome e só projetos em desenvolvimento)

- Depende do Painel com o PR #88 (em produção, tag `publicado-2026-12-13l`), que acrescentou campos sem quebrar a API antiga:
  - `GET eu` → `espacos: [{id, nome}]` (o `nome` pode faltar; `spaces` continua igual);
  - `GET projetos?space=` → em cada projeto, `aprovado` (boolean) e `temCru` (boolean).
- **Parceiros pelo nome** (tela Painel): `EspacoNome.label` = **apelido do usuário** > **nome real** (`espacos[].nome`, guardado nas preferências para uso sem internet) > `"Espaço N · id curto"`. Sem `espacos` (API antiga) não quebra.
- **Só projetos em desenvolvimento** (`painel/ProjetoFiltro.kt`): aparece o projeto com `tipo` = `"video"` (ou tipo vazio) **e** `aprovado != true` **e** `temCru != true`. Campo ausente ou com tipo inesperado (API antiga) = em desenvolvimento (aparece). Lista vazia → "Nenhum projeto em desenvolvimento neste parceiro."
- Dentro do projeto: os `teleprompter*.txt` para baixar, como antes. Cache offline intacto (o roteiro baixado fica no celular mesmo se o projeto sair da lista). Só GET, chave cifrada. Guia "?" atualizado. Testes em `ProjetoFiltroTest`.

## Novidades da v0.3.5 (Guia "?" e Configurações mais limpas)

- **Botão Guia "?"** semi-esférico azul e branco (gradiente radial, brilho especular no topo, borda clara e sombra suave; ripple ao tocar), na **tela inicial** (cabeçalho, ao lado do título) e na **barra superior das Configurações**. `focusProperties { canFocus = false }`: o controle Desview T3 nunca o foca nem clica.
- **Guia completo** (mesmo conteúdo nos dois lugares) em `core/AppGuide.kt`, desenhado por `ui/Guide.kt` como camada rolável por cima da tela (mesma janela, sem `Dialog`): gestos na tela, Configurações e gravação, controle Bluetooth (rótulos gerados do mapeamento atual/calibrado, com o padrão OK/joystick/B/Select) e roteiros do Painel × locais. Os números vêm das constantes reais (`GuideMath`, `PinchMath`, `SplitMath`, `SpeedControl`, `OneFingerDrag.HOLD_MS`). "Fechar" ou Voltar do Android fecham só o guia; nas Configurações o texto pausa e o controle é ignorado enquanto ele está aberto, e toques não passam para o texto.
- **Configurações mais limpas:** removidas a faixa fixa de dicas de gestos ("Na prévia: …") e o parágrafo de comandos do controle no fim da lista; o conteúdo foi para o Guia.
- Gestos e navegação da v0.3.4 inalterados. Testes do guia em `AppGuideTest`.

## Novidades da v0.3.4 ("carregar o dedo" para mover o texto)

- **Segurar ~350 ms + arrastar = mover o texto (letreiro)**, em Gravar e na prévia de Configurações: 1 dedo fora da faixa da linha guia, parado (dentro do touchSlop) por `OneFingerDrag.HOLD_MS` = 350 ms → vibração leve (`HapticFeedbackConstants.LONG_PRESS`), selo "Mover texto", tracker de espelho cancelado e Play pausado. A partir daí o texto segue fisicamente o dedo na vertical (rawY; com espelho V, `scaleY = -1`, o sentido local inverte), limitado a `0..maxOffset()`, até `ACTION_UP`. Segurar e soltar sem arrastar não dispara toque (Play/Pausa) nem espelho.
- **Arraste direto (sem segurar) continua com os 4 espelhos direcionais idempotentes** da v0.3.1 (→ H normal, ← H ligado, ↓ V normal, ↑ V ligado; ≥ 52 dp, eixo dominante 1,5×, diagonal rejeitada).
- Arraste que começa na faixa da guia continua movendo só a guia (5%–95%); 2º dedo cancela espelho/mover texto e vira pinça (letra/margem); toque rápido = Play/Pausa; engrenagem ⚙ e retorno ao sair das Configurações (v0.3.3) e controle Desview T3 inalterados.
- Lógica pura em `core/OneFingerDrag.kt` (PENDING → DIRECT ou HOLD_SCROLL; o cronômetro e o movimento podem completar o "carregar", sem depender da ordem), testada em `OneFingerDragTest`.

## Novidades da v0.3.3 (toque = Play/Pausa, engrenagem e retorno ao sair das Configurações)

- **Gravar: toque simples = Play/Pausa** (`onTap` → `togglePlay()`), com a mesma regra do OK do controle (3-2-1 só na saída do topo do roteiro; retomar no meio é imediato). Arraste da guia, pinça e deslize de espelho consomem o gesto e não viram toque.
- **Engrenagem ⚙** no canto superior esquerdo de Gravar (mesmo estilo do "Sair" à direita, `focusProperties { canFocus = false }`). Ela ou o **Select** do controle pausam e abrem a **tela completa de Configurações** (prévia 60% / ajustes 40%, divisória arrastável) **na mesma Activity**: a mesma `PrompterView` (roteiro e `offsetPx`) passa de Gravar para a prévia. O painel semitransparente por cima de Gravar (v0.2.2) foi substituído por essa tela.
- **Sair / Voltar das Configurações volta para a origem** (lógica pura em `core/ScreenNav.kt`, testada em `ScreenNavTest`): vindo de Gravar → volta para Gravar, mesmo roteiro e ponto, pausado, com os ajustes novos (Select de novo também volta); vindo da tela inicial → fecha para a lista. O botão de baixo mostra "Voltar à gravação" ou "Voltar à lista". Voltar do Android em Gravar continua ignorado.
- **Posição exata nas trocas de tela:** a re-medição do texto usa uma âncora (caractere do início da linha + fração da linha) recalculada só quando o texto se moveu, então idas e voltas não acumulam erro.
- **Selo de ~1 s centralizado** no topo, abaixo da linha dos botões ⚙/Sair (76 dp em Gravar; 12 dp na prévia) — nunca encosta nos botões, com ou sem espelho.

## Novidades da v0.3.2 (correção do arraste da linha guia + faixa 5%–95%)

- **Bug corrigido:** desde a v0.3.0 o arraste da linha guia andava 1 quadro e congelava (em `ACTION_MOVE` a condição exigia `!gestureConsumed`, que o próprio início do arraste ligava). Agora a máquina de estado pura `core/GuideDrag.kt` (IDLE → GRABBED → DRAGGING) decide o início do arraste (touchSlop), atualiza a posição em **todo** `ACTION_MOVE` até `ACTION_UP/CANCEL` e devolve a posição final para salvar (`commit` síncrono + slider sincronizado).
- **Sem pulo ao pegar:** a guia segue o deslocamento do dedo desde o toque (antes saltava para a posição exata do dedo, até 32 dp).
- **Espelho vertical:** `event.y` é local da View; ao despachar o toque, o Android aplica a inversa de `scaleX/scaleY = -1`, então o Y bate com o desenho da guia e ela acompanha o dedo na tela sem inversão. A prévia de Configurações usa a mesma `PrompterView` (via `AndroidView`), com o mesmo comportamento. O gesto de espelho H/V continua em `rawX/rawY` e nunca dispara se o toque começou na faixa da guia.
- **Convivência:** 2º dedo durante o arraste da guia → a posição é salva e o gesto vira pinça (letra/margem); divisória de Configurações (Compose, fora da View) inalterada; controle Desview T3 inalterado.
- **Faixa da linha guia liberada de 15%–60% para 5%–95%** (`GuideMath.MIN_PCT/MAX_PCT`, usados no arraste, no slider e em `Prefs`).

## Novidades da v0.3.1 (espelho por gesto direcional)

- **Gesto direcional IDEMPOTENTE** (não é alternância) para **Espelho H** e **Espelho V**, em **Gravar** e na **prévia** de Configurações:

| Deslize (1 dedo, coordenadas físicas da tela) | Resultado |
|---|---|
| esquerda → direita (ΔrawX > 0) | Espelho H **desligado** ("Espelho H: Normal") |
| direita → esquerda (ΔrawX < 0) | Espelho H **ligado** ("Espelho H: Ligado") |
| cima → baixo (ΔrawY > 0) | Espelho V **desligado** ("Espelho V: Normal") |
| baixo → cima (ΔrawY < 0) | Espelho V **ligado** ("Espelho V: Ligado") |

- Repetir o mesmo sentido mantém o estado; só muda no sentido contrário. Medido **só** em `MotionEvent.rawX/rawY` (as coordenadas locais invertem com `scaleX/scaleY = -1`).
- Deslocamento firme (≥ 52 dp) e eixo dominante (|Δ| > 1,5 × o outro eixo); diagonal rejeitada; dispara uma vez por gesto (ao cruzar o limiar ou ao soltar). Selo de ~1 s no canto (espelhado com o texto), mostrado mesmo se o estado já era aquele.
- Salvo na hora em Prefs (`commit`) e sincronizado com os switches de Espelho H/V (e vice-versa).
- **Convivência:** arraste que começa na faixa da linha guia (±32 dp) move a linha guia e nunca aciona espelho; um 2º dedo cancela o gesto de espelho e vira pinça (letra/margem, inalterada); arraste que virou espelho não conta como toque (não abre o painel em Gravar nem dá Play na prévia); divisória de Configurações (Compose, fora da View) e controle Desview T3 inalterados.
- Lógica pura em `core/MirrorGesture.kt`, testada em `MirrorGestureTest.kt`.

## Novidades da v0.3.0 (gestos diretos, Configurações compactas e Fase 3: painel somente leitura)

- **Gestos direto na tela** (em **Gravar** e na **prévia** de Configurações; salvos na hora como padrão, com selo de ~1 s no canto, espelhado com o texto):
  - **Pinça vertical** (2 dedos): afastar = letra maior, aproximar = menor (24–96 sp) → `Letra 52`.
  - **Pinça horizontal**: afastar = margem menor (texto mais largo), aproximar = maior (0–35%) → `Margem 12%`.
  - **Trava de eixo:** decidida no começo da pinça (após ~14 dp, pela razão |Δy| × |Δx| da distância entre os dedos); travada, nunca mistura letra e margem até soltar os dedos.
  - **Linha guia arrastável** (±32 dp, 15–60%) agora também na prévia, sincronizando o slider → `Linha guia 34%`.
  - Pinça e arraste consomem o gesto: não disparam Play/Pausa (Gravar) nem abrem o painel por engano. Controles do Desview T3 inalterados.
  - Lógica pura e testada em `core/PinchMath.kt` (`PinchMath`, `SplitMath`) e `core/GuideMath.kt`.
- **Configurações redesenhadas:** barra de ações fina de 1 linha (**Sair · Testar prévia · Início do roteiro**), prévia ao vivo com contorno amarelo e rótulo "Prévia ao vivo" (60% da altura por padrão) e **divisória arrastável** (alça de 28 dp) entre prévia e ajustes, de 30% a 70%, salva automaticamente. Deitado, a divisão é lado a lado.
- **Fase 3 — Painel (somente leitura):** botão na lista principal. Chave do agente (`pa_…`) colada uma vez, validada (`^pa_[A-Za-z0-9_-]{20,80}$`), **Testar conexão** (`GET eu`: nome do agente e nº de espaços), **Trocar chave**, **Apagar chave**; apelido local por espaço (a API não devolve o nome do espaço). Fluxo: espaço → projeto → `teleprompter*.txt` → **Baixar**.
  - **Cache offline** (`files/painel/`, arquivo privado): seção **"Do painel"** (selo *offline*) separada dos **textos avulsos** (que seguem no mesmo `scripts.json`, sem migração). **Verificar atualizações** compara o md5; se mudou: selo "Atualização disponível" e **Atualizar**. Sem internet usa o cache. **Remover do celular** apaga só a cópia local. Roteiros do painel são somente leitura no app (sem Editar) e gravam igual aos avulsos (TAKE/CORTE/CENA/BLOCO).
  - **Cliente HTTP só GET** e só `https://painel.caetanomilani.com.br/api/agente/v1/` (garantido no código e em teste); nunca chama `guia` nem POST/PATCH/PUT/DELETE. Download por `Range` em fatias (até 16 MB), junta e confere MD5 (`X-File-MD5` e md5 da listagem); texto UTF-8 sem BOM, quebras `\n`. Timeouts 15 s/30 s, tudo fora da thread principal, mensagens do servidor (`{"error": …}`) mostradas ao usuário.
  - **Chave cifrada** com AES-256-GCM, chave gerada no **Android Keystore** (não exportável); só IV + cifrado em SharedPreferences privadas. Nunca é logada nem mostrada inteira (só `pa_xxxx…`).
  - **Manifest:** permissão `INTERNET` (agora presente), `usesCleartextTraffic=false`, `network_security_config` sem cleartext, `allowBackup=false` e regras de backup/transferência que excluem tudo.

### Como obter a chave no painel

No painel: **Configurações → Agente IA** → no agente usado pelo teleprompter, **Gerar chave**, escolha o(s) espaço(s) e copie a chave `pa_…` (ela é mostrada uma vez só). No app: **Painel (somente leitura)** → cole → **Salvar e testar**. Para revogar, use **Revogar** no painel e **Apagar chave** no app.

## Novidades da v0.2.2 (ajustes pedidos após o teste da v0.2.1 no T3)

- **Botão "Sair"** fixo no cabeçalho da tela de Configurações (volta à lista sem o gesto Voltar do Android).
- **Configurações por cima da gravação:** no modo Gravar, toque simples na tela ou `Select` abre um painel semitransparente por cima do texto, sem perder a posição; tocar fora ou `Select` de novo fecha.
- **OK (Play/Pausa) corrigido:** 3-2-1 só no início do roteiro; pausar e apertar OK de novo retoma na hora, do mesmo ponto; OK durante a contagem cancela. Botão "Sair" não focável pelo controle. Teclas de confirmar/mídia (DPAD centro, Enter, Espaço, Play/Pausa) também funcionam como Play/Pausa se não estiverem calibradas para outra ação.
- **Linha guia arrastável com o dedo** na tela de gravação (faixa de ±32 dp, entre 15% e 60% da altura), salva na hora e sincronizada com o slider.
- **B = início do take** (`TAKE/CORTE/CENA/BLOCO`) no toque curto; **segurar B (≥ 600 ms) ou toque duplo (≤ 400 ms) = início do roteiro**.
- **Selo discreto de ~1 s no canto** (espelhado com o texto): `▶ Rodando`, `⏸ Pausado`, `Vel. 45`, `Início do take`, `Início do roteiro`, `Linha guia 34%`.

## Novidades da v0.2.1 (ajustes pedidos após o teste da v0.2.0 no T3)

- **4 botões por roteiro na lista:** **Gravar** (tela limpa: só texto, linha guia e um botão discreto "Sair"; tocar na tela = Play/Pausa; `Select` mostra só um aviso rápido de status), **Configurações** (ajustes + prévia ao vivo com botão de testar), **Editar** e **Excluir** (com confirmação).
- **Velocidade do controle vira o padrão:** acelerar/desacelerar pelo controle grava a velocidade na hora (`commit` síncrono) para os próximos vídeos.
- **Brilho por faixa em relação à linha guia:** linha de leitura (padrão 100%, 40–100%), texto ainda não lido (55%, 15–100%) e já lido (30%, 10–100%), com transição suave. Máscara em coordenadas de tela (fixa na guia), recriada só quando mudam altura/guia/letra/brilhos — sem custo por quadro de rolagem; funciona com espelho H/V.
- **Tela nunca apaga em Gravar/Configurações:** `FLAG_KEEP_SCREEN_ON` reaplicado ao entrar e em `onResume`, `keepScreenOn` na View de leitura e na raiz, brilho fixo reaplicado em `onResume`; a flag só sai no botão "Sair".

## Situação — Fase 2 (v0.2.0): Teleprompter offline + calibração do controle

- **Biblioteca de textos avulsos (offline):** criar, editar, excluir e gravar. Os textos ficam só no celular (arquivo JSON privado do app, sem backup em nuvem). No primeiro uso aparece o roteiro de exemplo *Teste Desview T3 — Exemplo* (TAKE 1, 2 e 3).
- **Tela de gravação:** fundo preto puro, texto branco, tela cheia, tela sempre acesa, rolagem lisa a 120 Hz (mesma velocidade em 60 Hz), linhas TAKE/CENA/CORTE/BLOCO destacadas em amarelo suave.
- **Espelho horizontal** (ligado por padrão para o vidro) e **vertical** — só o texto, a contagem e o aviso rápido são espelhados; o painel de ajustes continua legível.
- **Ajustes** (aparecem ao pausar ou tocar na tela e somem no Play): letra 24–96 sp, margens 0–35% de cada lado, velocidade 1–100, linha guia (posição 15–60%; 5–95% a partir da v0.3.2), contagem Sem/3s/5s, brilho (sistema ou 10–100%), orientação Livre / Em pé / Deitado e "Travar rotação ao gravar". Tudo é salvo automaticamente.
- **Controle Desview T3** com mapeamento padrão real (capturado no Galaxy S22+):

| Ação | Botão padrão |
|---|---|
| Play / Pausa | Gatilho **OK** (`BUTTON_A` 96/304) |
| Acelerar | Joystick **↑** (`AXIS_HAT_Y -1`) |
| Desacelerar | Joystick **↓** (`AXIS_HAT_Y +1`) |
| Avançar texto (~120 dp) | Joystick **→** (`AXIS_HAT_X +1`) |
| Voltar texto (~120 dp) | Joystick **←** (`AXIS_HAT_X -1`) |
| Voltar ao início | **B** (`BUTTON_B` 97/305) |
| Aviso rápido de status (v0.2.1) | **Select** (`BUTTON_SELECT` 109/314) |

- **Calibrar controle:** toque numa ação e aperte o botão ou mova o joystick; evita duplicidade e tem "Restaurar padrão Desview T3".
- **Diagnóstico** (da v0.1.0) continua disponível como ferramenta auxiliar.
- Nenhuma permissão de internet nesta fase (a partir da v0.3.0 há `INTERNET`, só para ler o painel).

## Situação — Fase 3 (v0.3.0): concluída

- Roteiro de gravação baixado do painel com chave somente‑leitura e uso offline (ver "Novidades da v0.3.0").

## Tecnologia

Kotlin nativo + Jetpack Compose (telas) + `View` própria com `Choreographer`/`StaticLayout` (texto rolante) · minSdk 26 · targetSdk 35.

## Compilar e testar

```bash
export JAVA_HOME=/caminho/jdk-17
export ANDROID_HOME=/caminho/android-sdk
# Assinatura (opcional): arquivo signing.properties FORA do repositório
export T3_SIGNING_PROPS=/caminho/seguro/signing.properties
./gradlew testDebugUnitTest assembleRelease
```

O arquivo de assinatura (`.jks`) e as senhas **nunca** ficam neste repositório.
