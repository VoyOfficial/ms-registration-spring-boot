---
type: session
date: 2026-12-31
workitems: [ISSUE-87]
tags: [session, bugfix, place, recommendations, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-87]]
parent_session: [[2026-12-31-issue-87-pagesize-range-validation-lean-plan]]
---

# Session: Issue 87 — lean-checks do plano de pageSize e range

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/87-pagesize-range-validation` em `72fd451`. Conferir o plano da #87, fechar gaps reais em `plan.md` e `checks.md`. Sem código de produção, sem pull request.

## Completado

- [x] Plano e checks lidos no HEAD da branch; issue #87 e irmãs #80–#99 conferidas
- [x] Causa atual confirmada: `pageSize<=0` e `range<0` caem no padrão com 200
- [x] Gaps reais fechados em `specs/87-pagesize-range-validation/plan.md` e `checks.md`
- [x] Commit `3974f7f` e push da branch; nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- A prova HTTP podia cair no H2 de `src/test/resources/application.yaml`; agora exige `NearbyV2PostgresSupport.register` e `recreateAndMigrate`
- As chaves i18n novas precisam de `message = "{chave}"` nas anotações; senão o Bean Validation devolve o texto padrão em inglês
- `OpenApiDocsSmokeTest` passa a afirmar as duas chaves novas no 400 de recomendações
- C5 também impede validação de latitude/longitude (#85) e mudança de `nextPageToken` (#86) neste diff
- Landing do teste cita `@AutoConfigureMockMvc`, coordenadas do seed V21 e corpo 400 sem a lista padrão

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/87-pagesize-range-validation/plan.md` | Gaps de i18n, Postgres e Landing fechados |
| `specs/87-pagesize-range-validation/checks.md` | C1–C10 com provas mais estritas |
| `docs/obsidian/Sessions/2026-12-31-issue-87-pagesize-range-validation-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-87.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | #87 aponta para o lean-checks |

## Relacionado

- [[ISSUE-85]]
- [[ISSUE-86]]
- [[ISSUE-90]]
- [[ISSUE-93]]
- [[Modules/place]]

## Próximo passo

Implementação numa sessão nova: ler o plano e `checks.md`, aplicar o Landing, provar C1–C10. Sem pull request.
