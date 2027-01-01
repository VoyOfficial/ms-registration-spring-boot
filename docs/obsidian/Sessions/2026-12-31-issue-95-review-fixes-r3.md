---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, review]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-review-fixes-r2]]
---

# Session: Issue 95 — correções da revisão round 3

## Objetivo

Corrigir C3 (tokens curtos e títulos) e provar o par da issue com o tipo Google real, em `fix/95-duplicate-places`. Sem pull request, sem `/speckit.verify`.

## Completado

- [x] Núcleo da rua guarda tokens curtos e títulos normalizados (`sao`, `dom`, `paz`)
- [x] `São Pedro` / `Dom Pedro` não casam com `Pedro`
- [x] `Estr.` vira `estrada`; `Dr.` vira `doutor`; tipos de logradouro diferentes não casam
- [x] Porta após vírgula ignora número de complemento
- [x] Place Details ao vivo: gêmeo Google `ChIJP4k21VoyGZURcbV7QqAjnUs` com `tourist_attraction`
- [x] Heal IT funde semente V21 em branco com esse formato de tipos
- [x] C3 e C10 marcados depois das provas
- [x] `./mvnw clean verify` verde: Surefire 602/0/0/0, Failsafe 70/0/0/2

## Próximo passo

Nova verificação independente. Sem pull request.
