# CONTINUAR — Teleprompter T3 (estado em 13/12/2026)

## Onde estamos
- **Versão publicada: v0.3.6** (versionCode 11) — GitHub Release "Latest", commit `95a08c0` na `main`, tag `v0.3.6`.
  APK: https://github.com/drcaetanomilani/teleprompter-t3/releases/download/v0.3.6/teleprompter-t3-v0.3.6.apk (1.183.563 bytes),
  cópia em `/workspace/teleprompter-desview/releases/` com `notes-v0.3.6.md`.
- Assinatura conferida (SHA-256 `8b05f947…4e4c847`). **140 testes JVM, 0 falhas.**
- Como compilar/assinar/publicar: ver **CLAUDE.md**.

## Histórico curto das versões
- v0.3.0 gestos (pinça letra/margem, linha guia), Configurações com prévia 60% + divisória, Fase 3 painel somente leitura + cache offline.
- v0.3.1 espelho H/V por deslize direcional idempotente.
- v0.3.2 correção do arraste da linha guia (congelava) + faixa 5–95%.
- v0.3.3 toque = Play/Pausa em Gravar, engrenagem ⚙, Configurações completas na mesma Activity, Sair volta à origem.
- v0.3.4 segurar ~350 ms + arrastar = mover texto (arraste direto mantém os 4 espelhos — decisão do Dr. Caetano após correção).
- v0.3.5 botão Guia "?" (tela inicial e Configurações) + guia completo (`core/AppGuide.kt`); Configurações sem faixas de dicas.
- v0.3.6 parceiros pelo nome (`GET eu` → `espacos[].nome`; apelido > nome real > "Espaço N · id") e só projetos em
  desenvolvimento (`ProjetoFiltro`: tipo vídeo/vazio E `aprovado != true` E `temCru != true`; campo ausente = aparece).
  Depende do Painel PR #88 (tag `publicado-2026-12-13l`).

## Decisões em vigor
- Espelho V CONTINUA no gesto direto (↓ normal, ↑ ligado); mover texto só com "carregar o dedo" (~350 ms).
- App só GET no painel; nunca `GET guia`. Chave cifrada no Keystore. Cache offline separado dos textos avulsos.
- Guia "?" é camada Compose por cima (controle ignorado enquanto aberto; Voltar fecha só o guia).
- Projetos fora do filtro somem da lista, mas roteiros já baixados permanecem no celular.

## Pendências / pontos de atenção
- **Nada foi validado em aparelho real nem com chave `pa_` real** (sem chave disponível): conferir no T3 — esfera do "?",
  gestos (pinça, guia, espelhos, mover texto), ida/volta Gravar↔Configurações mantendo a posição, nomes dos parceiros
  (exige tocar "Testar conexão" uma vez) e o filtro de projetos.
- **Efeito colateral no painel:** abrir um projeto no app chama `GET projetos/<nome>`, que no servidor pode converter o
  teleprompter para .txt, criar a tarefa `confirmar_roteiro_gravacao` e congelar os selos do projeto. Informado ao Dr. Caetano;
  sem decisão ainda. Possível melhoria futura no painel: rota leve só com `arquivos.roteiros` sem efeitos.
- `GET eu` sem chave responde 401 (conferido em 13/12/2026).

## Próximos passos sugeridos
1. Teste de campo da v0.3.6 no Desview T3 com a chave real e coletar ajustes do Dr. Caetano.
2. Decidir sobre os efeitos colaterais do `GET projetos/<nome>` (rota leve no painel, feita por quem cuida do painel).
3. Seguir o fluxo padrão de release do CLAUDE.md para a próxima versão (v0.3.7 / versionCode 12).
