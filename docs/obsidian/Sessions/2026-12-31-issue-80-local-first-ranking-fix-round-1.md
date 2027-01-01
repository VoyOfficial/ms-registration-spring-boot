---
type: session
date: 2026-12-31
workitems: [ISSUE-80]
tags: [session, bugfix, place, nearby, v2, implement]
status: in-progress
parent_workitem: [[ISSUE-80]]
parent_session: [[2026-12-31-issue-80-local-first-ranking-implement]]
---

# Session: Issue 80 — fix round 1

## Objetivo

Corrigir os itens bloqueantes e de correção da verificação independente e da revisão em `fix/80-local-first-ranking` a partir de `509151e`. Sem pull request.

## Completado

- [x] Ranking do discover carrega vínculos e hotspots em lote
- [x] Prova HTTP de `origin=GOOGLE` com vínculo OSM
- [x] Detector de rede casa palavra inteira; compacto só para apóstrofo
- [x] Tipos OSM/FSQ de visita entram na lista default
- [x] Nearby aplica `VisitPlacePolicy` também com `placeType`
- [x] Observação ordena não-rede antes de rede
- [x] Merge normal de `a615de0` com as provas HTTP e de detector mais fortes
- [x] Merge normal de `a06258c` com as notas de sessão do lean-checks
- [x] `./mvnw clean verify` verde depois do merge: Surefire 589, Failsafe 60, 2 skipped

## Relacionado

- [[ISSUE-80]]
- [[2026-12-31-issue-80-local-first-ranking-implement]]

## Próximo passo

Nova verificação independente. Sem pull request.
