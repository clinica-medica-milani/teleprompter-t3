# CLAUDE.md — Teleprompter T3

App Android (Kotlin + Jetpack Compose + `PrompterView` própria com `Choreographer`/`StaticLayout`) feito sob medida para o
Dr. Caetano Milani usar no **Desview T3** (tela atrás do vidro + controle Bluetooth HID). Repositório: `clinica-medica-milani/teleprompter-t3`
(organização da Enterprise Clinica Medica Milani; antes ficava na conta pessoal `drcaetanomilani`).
Estado atual e pendências: ver **CONTINUAR.md**. Formato e biblioteca do teleprompter no Painel (só leitura):
`/workspace/aprovacoes-2026-12-09/deploy-main/functions/shared/teleprompter.js` (`tpValidar`) e `functions/teleprompter-biblioteca.js`.

## Regras de trabalho (sempre)
- **Segredos:** nunca abrir, imprimir, copiar ou commitar `signing.properties`, `*.jks`/keystore ou senhas. A assinatura vem só da
  variável `T3_SIGNING_PROPS` (arquivo FORA do repo). Nunca commitar APK. Conferir `git status` antes de cada commit.
- **Não tocar:** sessão tmux `prs78`; `/workspace/analise-painel-0009-0010/painel-caetanomilani`. O código do painel em
  `/workspace/aprovacoes-2026-12-09/deploy-main` é **somente leitura** (consultar contrato da API; nunca alterar/deployar o painel,
  DNS, site ou Drive).
- **Tag / Release só quando a tarefa pedir explicitamente.** Push de mudança de código segue o que a tarefa pedir; mas o
  registro de andamento SEMPRE sobe ao GitHub no fim da sessão (regra abaixo).
- **REGRA FIXA DO DR. CAETANO — encerramento de sessão:** toda sessão de trabalho só termina depois de atualizar o arquivo de
  continuidade do projeto (neste repositório: **`CONTINUAR.md`**) — nunca incluindo senhas, tokens, `.env` ou dados sensíveis —
  e subir (push ou PR) para o GitHub (`clinica-medica-milani/teleprompter-t3`) antes de encerrar, para que o andamento nunca
  fique preso só na máquina local ou na pasta `.claude`. Se a tarefa pediu "só commit local" de código, suba o registro por PR
  (ou pergunte) em vez de empurrar o código para a `main`.
- **App somente leitura no painel:** rotas usadas: `GET teleprompter` e `GET teleprompter/<id>`; o cliente HTTP só faz GET (garantido em `PainelClient.request` e em teste); nunca chamar
  `GET guia` (grava "lido") nem POST/PATCH/PUT/DELETE. Chave `pa_…` cifrada (AES-256-GCM, Android Keystore), nunca logada.
- Se a API não trouxer a informação necessária, **parar e descrever as opções** em vez de inventar regra ou fazer N chamadas pesadas.
- Lógica nova vai em funções **puras** (`core/` ou `painel/`) com testes JVM; testes não podem depender de `org.json` (stub do
  android.jar) — usar `painel/MiniJson.kt`.
- Não mudar gestos/controle sem pedido explícito (ver "Gestos" abaixo). Textos ao usuário em português simples.
- Commits terminam com as linhas de atribuição pedidas pelo sistema (Co-Authored-By / Claude-Session).

## Build, testes, assinatura e release
```bash
export JAVA_HOME=/home/box/tools/jdk-17 PATH="/home/box/tools/jdk-17/bin:$PATH" ANDROID_HOME=/home/box/android-sdk
export T3_SIGNING_PROPS=/workspace/teleprompter-desview/keystore/signing.properties
./gradlew clean testDebugUnitTest assembleRelease          # APK: app/build/outputs/apk/release/app-release.apk
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
#   SHA-256 do certificado TEM de ser 8b05f947a9efc483a704801ff085491dda7c9994536f5c917403710ec4e4c847
```
- Contagem de testes: somar `tests/failures/errors` dos XML em `app/build/test-results/testDebugUnitTest/`.
- Versão: `app/build.gradle.kts` (`versionCode`, `versionName`) — subir os dois a cada release.
- Entrega padrão: copiar APK para `/workspace/teleprompter-desview/releases/teleprompter-t3-vX.Y.Z.apk`, escrever
  `notes-vX.Y.Z.md` (português leigo, estilo das anteriores) na mesma pasta, seção "Novidades da vX.Y.Z" no README,
  commit na `main`, `git push`, `git tag -a vX.Y.Z`, `git push origin vX.Y.Z`,
  `gh release create vX.Y.Z <apk> --title "Teleprompter T3 vX.Y.Z" --notes-file <notes> --latest`,
  e validar `curl -sI -L https://github.com/clinica-medica-milani/teleprompter-t3/releases/download/vX.Y.Z/teleprompter-t3-vX.Y.Z.apk` → 200.
- O tamanho do APK costuma repetir entre versões (preenchimento da assinatura); conferir pelo hash/versionCode, não pelo tamanho.

## Arquitetura (resumo)
- `MainActivity` — barra FIXA (ícones ☁ Painel, 🔧 Diagnóstico, "?" + artes CALIBRAR CONTROLE · + NOVO TEXTO · TELEPROMPTER
  = config PADRÃO) e lista rolável "Do Painel" (cópias baixadas) + "Meus textos" (`scripts.json`); cada cartão com grade 2x2 de
  artes GRAVAR · TELEPROMPTER (config do roteiro) / EDITAR TEXTO · APAGAR (confirmação). Desde a v0.4.1 cada roteiro é
  uma barra retrátil (acordeão, `core/Acordeao`): só uma aberta (amarela) mostra a grade; fechada = nome inteiro · equipe + aviso.
  v0.4.2: "Já gravei" → seção cinza "Gravados" no fim (`core/Indice`, prefs `t3_gravados`; v0.4.3: ✔ verde); abrir rola até caber.
  v0.4.3: ☁ PISCA (com o número) enquanto houver roteiro novo não baixado (`BibliotecaLogic.novosParaBaixar`). Artes: `res/drawable-nodpi/btn_*.webp`
  (originais em `/workspace/teleprompter-desview/botoes-v040/`), via `ui/ArtButton`. Atualização SEMPRE automática (v0.4.3, `painel/Sincronia`): ao abrir/voltar e a cada
  2 min com a tela inicial ou do Painel aberta (mín. 30 s entre consultas), worker de 15 min em segundo plano e push.
- `PainelActivity` — só a relação: LISTA ÚNICA da biblioteca (`GET teleprompter`), linha "<titulo> · <espacoNome>" + botão-arte BAIXAR (`btn_baixar`, 2:1; discreto em Baixados);
  em cima desatualizados (aviso) e não baixados; abaixo da linha cinza "Baixados" (cinza, menor). Engrenagem ⚙ = menu
  Testar conexão / Trocar chave / Apagar chave (+ estado do aviso imediato); ⟳ = reserva; sem chave, o campo aparece direto. Sem botão Gravar.
- Roteiro que SAI do Painel (aprovado/apagado): a consulta seguinte APAGA a cópia (`PainelCacheStore.applyRemote` → `removidos`) e
  `Painel.esquecerRemovidos` limpa config própria, marca de Gravado e notificação. Não existe mais "fora do Painel".
- Push (v0.4.3): `painel/PushConfig` (config vinda em `GET teleprompter` → "push"; NADA no APK), `painel/PainelPush` (Firebase
  iniciado à mão, `FirebaseInitProvider` removido, auto-init desligado; tópicos via `PushLogic.plano`; `T3PushService` relê a lista),
  `T3App` (init + agenda o worker). Lado do painel: branch `teleprompter-push-app` (CLAUDE.md §103 do painel), sem deploy até OK do Caetano.
- Painel v0.4.0: `painel/PainelApi` (`roteiros()`, `roteiro(id)`), `painel/PainelCache` (`CachedScript` com `versao`,
  `versaoPainel`, `noPainel`, `editado`; `BibliotecaLogic` = estados/lista/avisos puros; `PainelSync.consultar/download`),
  `painel/RoteirosWorker` (WorkManager 15 min com rede, UPDATE; `agora()` = consulta única pós-push + `RoteiroNotifier`, canal "roteiros_painel"; "Roteiro novo" abre a tela do Painel).
- Config por roteiro: `core/ConfigRoteiro` — padrão = chaves antigas de `t3_prefs`; ajuste = JSON por id em
  `t3_config_roteiros`. Só roteiro nunca ajustado segue o padrão; "Voltar ao padrão" nas Configurações do roteiro.
- Formato do roteiro: `core/RoteiroFormato` (STORY/CHAMADO/VÍDEO/STORY DA NOITE — desde 24/12/2026; os nomes antigos PRÉ-VÍDEO/PÓS-VÍDEO
  continuam aceitos na leitura e aparecem com o nome novo, sem alterar o texto salvo; CORTE, takes `//` VISÍVEIS, um parágrafo por linha sem espaço extra (v0.4.1), "-" → "—";
  formato antigo inalterado). Usado por `PrompterView.setScript`.
- `prompter/PrompterActivity` — Gravar e Configurações na MESMA Activity (`core/ScreenNav`); uma única `PrompterView`
  passada entre telas via `PrompterHost` (FrameLayout novo + `removeView` do pai antigo). Guia "?" como camada Compose (não `Dialog`).
- `prompter/PrompterView` — texto rolante; toques: `GuideDrag` (linha guia), `PinchMath` (pinça), `OneFingerDrag` (1 dedo fora
  da guia) + `MirrorGesture`. Selo/HUD centralizado no topo (76 dp em Gravar, 12 dp na prévia).
- `core/` lógica pura testada; `painel/` API (MiniJson, PainelClient com transporte injetável, cache, filtro, nomes);
  `data/Prefs` (SharedPreferences), `data/ScriptStore`; `controller/ControllerBinding` (mapeamento e calibração).

## Gestos e controle (comportamento aprovado — manter)
- Toque rápido = Play/Pausa (3-2-1 só saindo do início; retomar no meio é imediato). Mesma regra do OK do controle.
- Arraste que começa na faixa da linha guia (±32 dp) = move a guia (5%–95%), contínuo até soltar, sem pulo.
- Arraste DIRETO fora da guia (rawX/rawY, ≥52 dp, eixo dominante 1,5×, idempotente): → H normal, ← H ligado, ↓ V normal, ↑ V ligado.
- Segurar ~350 ms parado fora da guia + arrastar = mover o texto (vibração, selo "Mover texto", pausa; respeita espelho V; 0..maxOffset).
  Segurar e soltar = nada.
- Pinça 2 dedos: vertical = letra (24–96), horizontal = margem (0–35%); trava de eixo; 2º dedo cancela gestos de 1 dedo.
- Gravar: ⚙ (canto sup. esquerdo) e "Sair" (direito), nunca focáveis pelo controle. Sair/Voltar das Configurações volta à origem.
- Controle padrão: OK (BUTTON_A) Play/Pausa · joystick ↑/↓ velocidade (passo 2, salva na config do roteiro aberto) · →/← avançar/voltar · B curto =
  início do take, segurar/duplo = início do roteiro · Select = abrir Configurações (de novo = voltar à gravação).
