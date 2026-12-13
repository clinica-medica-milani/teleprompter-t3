# CONTINUAR — Teleprompter T3 (estado em 13/12/2026)

## Onde estamos
- **Publicada: v0.4.0** (versionCode 12) — GitHub Release "Latest", tag `v0.4.0`.
  APK: https://github.com/drcaetanomilani/teleprompter-t3/releases/download/v0.4.0/teleprompter-t3-v0.4.0.apk (1.428.065 bytes),
  cópia em `/workspace/teleprompter-desview/releases/` com `notes-v0.4.0.md`. Assinatura conferida (SHA-256 `8b05f947…4e4c847`).
- **150 testes JVM, 0 falhas.**
- Fase B (13/12/2026): contrato conferido no código publicado do Painel (PR #89): lista `{"roteiros":[…]}`, item sem
  envelope, `id` = 24 hex (sha256 de espaço+projeto), `versao` = sha256(texto)[0..16] igual na lista e no item, 404 fora
  da chave, 401 sem chave. Títulos comparados como o `tpTitulo` do Painel (letras e dígitos, sem acento/caixa).

## v0.4.0 — o que mudou
- Biblioteca do Painel: lista ÚNICA (`GET teleprompter`, tolerante a `roteiros`/`itens`/array puro e campos ausentes);
  removidos espaços/projetos/apelidos/`ProjetoFiltro`/`GET eu`/`projetos`/download por Range. Prefs antigas limpas (schema 2).
- Baixados (linha cinza), versão guardada; desatualizado volta para cima com aviso PISCANDO (fundo pulsa; estático com
  "Remover animações"; contentDescription + liveRegion) na lista do Painel, no cartão da tela principal, em Gravar
  (só parado, embaixo) e nas Configurações. Roteiro removido do Painel: cópia fica, selo "não está mais no Painel".
- Notificações: WorkManager periódico 1 h (rede) + ao abrir o app; "Roteiro atualizado: <título> · <equipe>" e
  "Roteiro novo: …" (1ª consulta só memoriza; não repete a mesma versão). POST_NOTIFICATIONS com explicação antes (1 vez).
- Formato novo no teleprompter (`core/RoteiroFormato`): `//` NÃO aparece → vira rótulo discreto "Take N" + linha em
  branco entre takes; B (curto) volta ao início de take/seção/corte.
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
