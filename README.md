# Teleprompter T3

App Android de Teleprompter dedicado para o **Desview T3** (celular com tela AMOLED 120 Hz atrás do vidro + controle remoto Bluetooth HID original da Desview).

Feito sob medida para o Dr. Caetano Milani, substituindo o app oficial (com anúncios, tela que apaga e ajustes travados).

## Situação atual — Fase 1 (v0.1.0): Diagnóstico do Controle

Esta primeira versão **ainda não é o teleprompter**. Ela serve para descobrir exatamente o que cada botão do controle Desview envia para o Android, nas duas posições da chave lateral (**KEY** e **GAME**):

- Lista os controles/teclados/mouses Bluetooth conectados (nome, `vendorId:productId`, tipo).
- Mostra em letras grandes o **último botão ou movimento do joystick**.
- Guarda o histórico dos últimos 100 eventos (mais recente no topo).
- Captura todas as teclas (inclusive Voltar, Volume e Mídia) para que nada “escape” para o Android durante o teste. O botão Liga/Desliga do celular continua funcionando normalmente.
- Botões na tela: **Copiar relatório**, **Limpar** e **Permitir Voltar / Sair**.

Tela preta pura (AMOLED), texto branco, tela sempre acesa, modo tela cheia.

## Como testar (Galaxy S22+)

1. Baixe o APK na página de [Releases](../../releases) e instale (permitindo “instalar apps desconhecidos” para o navegador, se o Android pedir).
2. Pareie o controle Desview pelo Bluetooth do celular.
3. Abra o **Teleprompter T3** e aperte cada botão, primeiro com a chave em **KEY**, depois em **GAME**.
4. Toque em **Copiar relatório** e cole o texto numa mensagem para a equipe.
5. Para sair: toque em **Permitir Voltar / Sair** e depois toque de novo (ou aperte Voltar).

## Próximas fases

- **Fase 2:** tela de leitura do teleprompter (espelhamento, tamanho da letra, largura útil, velocidade suave, linha guia, contagem 3‑2‑1) + calibração dos botões.
- **Fase 3:** baixar o roteiro de gravação do painel (chave somente‑leitura) com uso offline.

## Tecnologia

Kotlin nativo + Jetpack Compose · minSdk 26 · targetSdk 35.

## Compilar

```bash
export JAVA_HOME=/caminho/jdk-17
export ANDROID_HOME=/caminho/android-sdk
# Assinatura (opcional): arquivo signing.properties FORA do repositório
export T3_SIGNING_PROPS=/caminho/seguro/signing.properties
./gradlew assembleRelease
```

O arquivo de assinatura (`.jks`) e as senhas **nunca** ficam neste repositório.
