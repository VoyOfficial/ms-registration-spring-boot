---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, review]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-review-fixes]]
---

# Session: Issue 95 — correções da revisão round 2

## Objetivo

Corrigir C3/C10 e os bloqueios da revisão de `d87fab9` em `fix/95-duplicate-places`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Identidade de rua exige conjuntos iguais de tokens nucleares
- [x] Porta ignora número de apto/sala/bloco e número seguido de `de`
- [x] Os dois lados sem categoria e sem tipo específico não fundem; tipos genéricos não são sinal
- [x] `AddressDedupRule` e `PublishedPlaceFinder` entram no Landing
- [x] Plan, checks, testes e código alinhados
- [x] `./mvnw clean verify` verde: Surefire 601/0/0/0, Failsafe 69/0/0/2

## Próximo passo

Nova verificação independente. Sem pull request.
