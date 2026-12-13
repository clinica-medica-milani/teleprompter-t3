# Teleprompter T3

App Android de Teleprompter dedicado para o **Desview T3** (celular com tela AMOLED 120 Hz atrás do vidro + controle remoto Bluetooth HID original da Desview).

Feito sob medida para o Dr. Caetano Milani, substituindo o app oficial (com anúncios, tela que apaga e ajustes travados).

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
- **Ajustes** (aparecem ao pausar ou tocar na tela e somem no Play): letra 24–96 sp, margens 0–35% de cada lado, velocidade 1–100, linha guia (posição 15–60%), contagem Sem/3s/5s, brilho (sistema ou 10–100%), orientação Livre / Em pé / Deitado e "Travar rotação ao gravar". Tudo é salvo automaticamente.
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
- Nenhuma permissão de internet nesta fase.

## Próxima fase

- **Fase 3:** baixar o roteiro de gravação do painel (chave somente‑leitura) com uso offline.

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
