---
type: session
date: 2026-12-31
workitems: [ISSUE-81]
tags: [session, bugfix, place, opendata, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-81]]
parent_session: none
---

# Session: Issue 81 — lean-plan base própria vazia

## Objetivo

Rodar `/speckit.lean-plan` para a #81 em `fix/81-open-data-base` a partir de `develop` @ `6fcf079`. Só plano e checks. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #81 lida (QA 31/12/2026, produção Render, 272/272 `origin=GOOGLE`). Sem comentários na issue
- [x] Contexto: spec `specs/67-v2-nearby-local-first/`, decisões da #67, login #72, rate limit #73, senha #75, irmãs #80 e #82
- [x] Work Item `ISSUE-81` não existia; sessão anterior desta issue não existia
- [x] `specs/81-open-data-base/plan.md` com Problem, Flow, Impact, Relations, Surface, Landing, Criteria e decisões A–K
- [x] `specs/81-open-data-base/checks.md` com C1–C14 para `/speckit.verify`
- [x] Commit `95f7cb3` e push de `fix/81-open-data-base`

## Decisões adotadas

- A: URI de arquivo quando preenchida; senão OSM Overpass e CSV Cadastur ao vivo. FSQ OS só com URI
- B: provisionar município pelo limite OSM; sem seed de destino
- C: catch-up no wake se o último pipeline tiver mais de 20 h, mais o cron
- D: disparo admin HTTP 202 e GET da última corrida
- E: `job_run` e lock no Postgres, `V47`
- F: health `openData` com detalhes; status continua UP
- G: health sobe antes do catch-up; discover não ingere
- H: destino novo com quota 150/dia e pico 2.5
- I: `live-enabled` default true; teste desliga
- J: disparo admin funciona com jobs desligados
- K: só `V47__job_run.sql`; V1–V46 intactas

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/81-open-data-base/plan.md` | Plano lean da #81 |
| `specs/81-open-data-base/checks.md` | Checks C1–C14 |
| `docs/obsidian/Sessions/2026-12-31-issue-81-open-data-base-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-81.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #81 entra em Active |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-80]]
- [[ISSUE-82]]
- [[Modules/place]]
- [[2026-12-24-issue-67-lean-checks-after-develop-merge]]

## Próximo passo

Revisão humana de `specs/81-open-data-base/plan.md`. Depois, `/speckit.lean-checks` numa sessão nova. Sem pull request.
