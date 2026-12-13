# CONTINUAR — Teleprompter T3 (estado em 13/12/2026)

## Onde estamos
- **Publicada: v0.3.6** (versionCode 11) — Release "Latest", tag `v0.3.6`.
- **Em andamento: v0.4.0** (versionCode 12) — **FASE A concluída: commit LOCAL na `main`, sem push/tag/release.**
  Testes JVM: **147, 0 falhas**; `assembleDebug` OK; release sem assinatura medido em ~1,42 MB.
- **FASE B (aguardando aviso de que o Painel novo está no ar):** conferir o contrato real de `GET teleprompter` e
  `GET teleprompter/<id>` (nome do campo da lista, formato do `id`, `versao` igual na lista e no conteúdo), ajustar se
  preciso, build release assinado, notes-v0.4.0.md, README "Novidades da v0.4.0", push, tag, Release, curl 200.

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
- Contrato da API novo ainda NÃO conferido no servidor (Fase B). Id do roteiro aceito: `[A-Za-z0-9_.:-]{1,200}`.
- Worker não tem teste instrumentado (só a lógica pura `BibliotecaLogic.avisos` / `PainelSync.consultar`).
