# Teleprompter T3

App Android de Teleprompter dedicado para o **Desview T3** (celular com tela AMOLED 120 Hz atrás do vidro + controle remoto Bluetooth HID original da Desview).

Feito sob medida para o Dr. Caetano Milani, substituindo o app oficial (com anúncios, tela que apaga e ajustes travados).

## Situação atual — Fase 2 (v0.2.0): Teleprompter offline + calibração do controle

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
| Mostrar / ocultar ajustes | **Select** (`BUTTON_SELECT` 109/314) |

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
