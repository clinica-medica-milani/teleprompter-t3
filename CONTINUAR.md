# CONTINUAR — Teleprompter T3 (estado em 25/12/2026)

## 25/12/2026 — repositório de volta à conta pessoal; PRs #1 e #2 mesclados
- O repositório **voltou** da organização `clinica-medica-milani` para a conta pessoal **`drcaetanomilani/teleprompter-t3`**
  (GitHub Pro; continua **Público**). Usar `drcaetanomilani/teleprompter-t3` em todo git, PR e link.
  `origin` local = `https://github.com/drcaetanomilani/teleprompter-t3.git`.
- Mesclados na `main`: **PR #1** (nomes das partes: CHAMADO e STORY DA NOITE, detalhes abaixo) e **PR #2** (endereços do
  GitHub de volta para `drcaetanomilani`; CLAUDE.md atualizado). CodeQL verde. Nenhum PR de código aberto.
- CI: verificações rodam no runner self-hosted sob demanda da box (etiqueta `box-runner`); hoje o único job deste repositório é
  o CodeQL configurado no GitHub (não há `.github/workflows` no repositório). Publicações continuam no GitHub.
- **Sem versão nova nem APK:** a última publicada segue sendo a **v0.4.3**. A troca CHAMADO/STORY DA NOITE só chega ao
  celular numa próxima versão (v0.4.4), que depende do OK do Dr. Caetano.

## 24/12/2026 — nomes novos das partes do vídeo (PR #1, mesclado em 25/12/2026)
- Pedido do Dr. Caetano: `PRÉ-VÍDEO` → **CHAMADO** e `PÓS-VÍDEO` → **STORY DA NOITE** (mesmos nomes do Painel, PR #124 do painel).
- Mudou só o NOME MOSTRADO (`core/RoteiroFormato`: constantes `CHAMADO` e `STORY_NOITE`; guia "?" do app; comentários).
  A leitura aceita os nomes antigos e os novos (sem acento, qualquer caixa, com ":" ou hífen), então roteiros já
  baixados ou salvos e o formato que o Painel ainda grava (PRÉ-VÍDEO/PÓS-VÍDEO no `tpValidar`) abrem igual, já com
  os nomes novos. Nenhum texto salvo é reescrito; não há ID nem chave de persistência com esses nomes.
- Testes: 166 testes JVM, 0 falhas (1 teste novo: nomes novos e antigos dão o mesmo resultado); `assembleDebug` OK.
- Mesclado na `main` em 25/12/2026 (PR #1); ainda sem versão nova nem APK. Quando o Painel trocar os títulos no
  formato do teleprompter (em aberto no PR #124), o app já aceita. "STORY" continua "STORY" (o Painel chama a parte de
  "Story da Manhã", mas o título no .txt segue STORY) — se o título mudar para "STORY DA MANHÃ", o app precisa aceitar também.


## Atualização de 21/12/2026 — repositório na organização (só documentação) — HISTÓRICO
> Desatualizado desde 25/12/2026: o repositório voltou para `drcaetanomilani/teleprompter-t3` (ver acima).
> Os endereços `clinica-medica-milani` abaixo ficam só como registro do que foi feito em 21/12.
- O repositório foi transferido de `drcaetanomilani/teleprompter-t3` para **`clinica-medica-milani/teleprompter-t3`**
  (Enterprise Clinica Medica Milani; continua **Público**). O `origin` local já aponta para
  `https://github.com/clinica-medica-milani/teleprompter-t3.git`; fetch, tags e Releases v0.4.1–v0.4.3 conferidos.
  Links antigos de download redirecionavam (200). (Em 25/12 o repositório voltou para `drcaetanomilani`.)
- CLAUDE.md e este arquivo atualizados para o endereço novo; não havia workflows (`.github/`) nem URL do GitHub no código do app.
- Nova regra fixa no CLAUDE.md (continua valendo): toda sessão termina atualizando este `CONTINUAR.md` (sem dados sensíveis)
  e subindo ao GitHub (push ou PR). Nenhum código, versão ou APK mudou: o app continua na v0.4.3.
- **Confirmado pelo Dr. Caetano (21/12/2026):**
  1. Fica valendo o ajuste da regra de push: o andamento (este `CONTINUAR.md`) sobe SEMPRE ao GitHub no fim da sessão;
     nova versão, tag ou Release só com OK dele.
  2. Pode continuar citando aqui os NOMES das variáveis `TP_PUSH_APP_ID` e `TP_PUSH_API_KEY` (só os nomes; valores nunca
     entram no repositório, que é público).

## Onde estamos
- **Publicada: v0.4.3** (versionCode 15) — GitHub Release "Latest", tag `v0.4.3`.
  APK: https://github.com/drcaetanomilani/teleprompter-t3/releases/download/v0.4.3/teleprompter-t3-v0.4.3.apk (≈1,76 MB, maior
  por causa do Firebase Messaging), cópia em `/workspace/teleprompter-desview/releases/` com `notes-v0.4.3.md`.
  Assinatura conferida (SHA-256 `8b05f947…4e4c847`). **165 testes JVM, 0 falhas** (na `main` de hoje, com o PR #1: 166).
- Painel (PR #89): lista `{"roteiros":[…]}`, item sem envelope, `id` = 24 hex, `versao` igual na lista e no item,
  404 fora da chave, 401 sem chave. Títulos comparados como o `tpTitulo` do Painel (letras e dígitos, sem acento/caixa).
- **Push do Painel: PUBLICADO em 13/12/2026** (PR #90, merge 8e92754; só a `api`, revisão `painelapi-00093-zih`; etiqueta
  `publicado-2026-12-13n`). App Android "Teleprompter T3" registrado no Firebase (`1:684769968378:android:7d320baef3c0abff540943`);
  `TP_PUSH_APP_ID`/`TP_PUSH_API_KEY` em `deploy-main/functions/.env`. Envio de teste ao tópico de teste aceito pelo FCM.
  O site do painel NÃO foi republicado (só muda 1 frase do guia embutido). Falta ver no celular o "Aviso imediato: ligado" (menu ⚙).
  O `main` local do painel continua em 73e3e94 (nunca resetar nem dar push nele).

## v0.4.3 — o que mudou
- Atualização SEMPRE automática: ao abrir/voltar, a cada 2 min com a tela aberta, worker de 15 min (UPDATE troca o de 1 h)
  e push. Saiu "Verificar atualizações"; ⟳ do Painel = reserva.
- Roteiro novo: notificação (abre a tela do Painel) + ☁ piscando com o número; para quando não houver novo não baixado.
- Push FCM por tópico com configuração vinda do Painel (`push` na lista); nada no APK; Firebase iniciado à mão; sem `push`
  o app sai dos tópicos e segue só com as consultas. Viabilidade: OK; depende do deploy do PR #90.
- Roteiro que saiu do Painel: a cópia é APAGADA na consulta seguinte (inclusive editada e cópias v0.3.x), com config própria,
  marca de Gravado e notificação. Decisão: preferência do Caetano (não ficar roteiro velho). Sem internet nada é apagado.
  Atenção: trocar para uma chave com outros espaços apaga as cópias que não estão na biblioteca dessa chave.
- BAIXAR: arte nova `btn_baixar.webp` (gerador em `/workspace/teleprompter-desview/botoes-v040/baixar-gerador.py`).
- Gravados: ✔ verde na barra.

## v0.4.2 — o que mudou
- Tela principal: nome inteiro na barra; ao abrir, rola até o roteiro caber (BringIntoViewRequester); paisagem com barra
  superior numa linha. "Já gravei" → seção cinza "Gravados" no fim (`core/Indice`, prefs `t3_gravados`), "Voltar para a
  lista" desfaz. Decisão: gravado com versão nova CONTINUA em Gravados, com o aviso piscando.
- Tela do Painel: só a relação (linha = nome inteiro · equipe + ícone ⬇), Baixados em cinza menor, sem Gravar;
  engrenagem ⚙ com Testar conexão / Trocar chave / Apagar chave; ⟳ atualiza; sem chave, campo direto.

## v0.4.1 — o que mudou
- VÍDEO: cada parágrafo aparece com o `//` VISÍVEL no fim e o seguinte logo na linha de baixo; sem rótulo "Take N" e sem
  linha em branco (decisão do Dr. Caetano, revertendo a escolha da v0.4.0). B continua indo ao começo do parágrafo.
- Índice da tela principal: barras retráteis (acordeão), só uma aberta por vez (`core/Acordeao`); aberta = amarela com a
  grade 2x2; fechada = uma linha com título · equipe + selos ("fora do Painel", "editado") e aviso piscando compacto embaixo.

## v0.4.0 — o que mudou
- Biblioteca do Painel: lista ÚNICA (`GET teleprompter`, tolerante a `roteiros`/`itens`/array puro e campos ausentes);
  removidos espaços/projetos/apelidos/`ProjetoFiltro`/`GET eu`/`projetos`/download por Range. Prefs antigas limpas (schema 2).
- Baixados (linha cinza), versão guardada; desatualizado volta para cima com aviso PISCANDO (fundo pulsa; estático com
  "Remover animações"; contentDescription + liveRegion) na lista do Painel, no cartão da tela principal, em Gravar
  (só parado, embaixo) e nas Configurações. Roteiro removido do Painel: cópia fica, selo "não está mais no Painel".
- Notificações: WorkManager periódico 1 h (rede) + ao abrir o app; "Roteiro atualizado: <título> · <equipe>" e
  "Roteiro novo: …" (1ª consulta só memoriza; não repete a mesma versão). POST_NOTIFICATIONS com explicação antes (1 vez).
- Formato novo no teleprompter (`core/RoteiroFormato`); na v0.4.1 o `//` passou a aparecer (ver acima).
- Adendo 2: tela principal com barra fixa de artes + cartões 2x2; configuração por roteiro (padrão x ajuste);
  EDITAR TEXTO também nas cópias do Painel (só local, selo "editado no celular"; baixar de novo substitui).
  Cópias baixadas pela v0.3.x continuam abrindo (marcadas "não está mais no Painel").

## Decisões em vigor
- Espelho V CONTINUA no gesto direto; mover texto só com "carregar o dedo" (~350 ms).
- App só GET no painel; nunca `GET guia`. Chave cifrada no Keystore.
- Ajuste feito DURANTE a gravação de um roteiro (pinça, espelho, guia, velocidade) vale só para aquele roteiro e o
  torna "config. própria". Na tela PADRÃO (TELEPROMPTER da barra) a prévia usa o texto de exemplo.

## Pendências / pontos de atenção
- **Nada validado em aparelho real** nem com chave `pa_` real: conferir no T3 as artes (retrato/paisagem), a grade 2x2,
  o aviso piscando, a notificação (Android 13+ pede permissão), o formato novo rolando e o B nos takes.
- Contrato conferido só no código do Painel (sem chave `pa_` real): na primeira conexão real, conferir a lista e o download.
- Worker não tem teste instrumentado (só a lógica pura `BibliotecaLogic.avisos` / `PainelSync.consultar`).
