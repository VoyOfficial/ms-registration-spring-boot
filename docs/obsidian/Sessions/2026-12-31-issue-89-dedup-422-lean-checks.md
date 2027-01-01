---
type: session
date: 2026-12-31
workitems: [ISSUE-89]
tags: [session, bugfix, dedup, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-89]]
parent_session: [[2026-12-31-issue-89-dedup-422-lean-plan]]
---

# Session: Issue 89 — lean-checks do plano dedup 422

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/89-dedup-422` em `9d242d7b0216a6b87d46ecbd9218e7a0a34659d7`. Conferir o plano e os checks da GitHub #89. Sem código de produção, sem pull request.

## Completado

- [x] Issue #89 relida (sem comentários). Causa conferida em `ExceptionHandlerAdvice.usesUnprocessableValidation`
- [x] Probe: `POST /v1/admin/places/dedup/999999999/resolve` com `{}` ainda devolve **400**; `POST /v1/curators/places` com `{}` já devolve **422**
- [x] MockMvc com URI `/api/registration/...` sem `.contextPath("/api/registration")` devolve **404**; com `.contextPath`, o advice vê o path de produção
- [x] Gaps fechados em `specs/89-dedup-422/plan.md` e `checks.md` (commit `05a713e`)
- [x] `./mvnw clean verify` no pre-push: Surefire 575/0/0/0, Failsafe 60/0/0/2
- [x] Sem migration; V1–V46 intactas. Sem código em `src/`

## Gaps

- C2 pedia a URI de produção, mas MockMvc sem `.contextPath("/api/registration")` não chega no controller
- A reprodução da issue não manda `X-User-Token`; C1 exigia admin autenticado e C7 dizia só que o 422 “podia” continuar
- Criteria 1 incluía `decision` só com espaço; o Landing não pedia esse corpo
- C8 não citava o IT Postgres da issue
- O Handoff de `checks.md` omitia testes de regressão do Landing

## Decisões técnicas

- A prova MockMvc da URI de produção envia o prefixo **e** `.contextPath("/api/registration")`
- Sem `X-User-Token` e corpo `{}`, esta issue exige **422**; a #88 continua dona do 401
- Escopo permanece só no path de resolve do dedup

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/89-dedup-422/plan.md` | Landing, Surface e Criteria 1, 2 e 7 alinhados à reprodução e ao context-path |
| `specs/89-dedup-422/checks.md` | C1, C2, C7, C8 e Handoff com provas executáveis |
| `docs/obsidian/Sessions/2026-12-31-issue-89-dedup-422-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-89.md` | Link da sessão de lean-checks |
| `docs/obsidian/CURRENT_WORK.md` | #89 aponta para esta sessão |

## Relacionado

- [[ISSUE-89]]
- [[2026-12-31-issue-89-dedup-422-lean-plan]]
- [[Modules/place]]
- GitHub #88 (auth antes da validação; mesmo advice)

## Próximo passo

Implementação numa sessão nova, seguindo `specs/89-dedup-422/plan.md` e `checks.md`. Sem pull request.
