---
type: session
date: 2026-12-31
workitems: [ISSUE-93]
tags: [session, bugfix, place, recommendations, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-93]]
parent_session: none
---

# Session: Issue 93 — lean-plan do raio das recomendações

## Objetivo

Rodar `/speckit.lean-plan` para a #93 em `fix/93-recommendations-radius` a partir de `develop` (`6fcf079`). Só o plano e os checks. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #93 lida (QA 31/12/2026 contra produção no Render). Sem comentários. Work Item e sessão anteriores: não havia
- [x] Spec `specs/67-v2-nearby-local-first/` e contrato de `GET /v1/places/recommendations` lidos
- [x] Causa confirmada: `findActiveRecommendedPlaces` expande o raio de 5 em 5 km até `LIMIT_MAX_BOUNDING_BOX`; no Render o teto é 100, então `range=50` em Porto Alegre alcança Gramado (~79–84 km)
- [x] `specs/93-recommendations-radius/plan.md` e `checks.md` (C1–C13) com decisões A–H adotadas
- [x] Commit `63d409a` e push de `fix/93-recommendations-radius`
- [x] Work Item [[ISSUE-93]] criado

## Decisões técnicas

- A: não expandir; `range` ou default 10 km é teto duro
- B: haversine no service no raio efetivo; bounding box continua pré-filtro
- C: primeira página vazia continua 404
- D: default 10 km permanece, agora como teto
- E: seed V2.1 usa o mesmo raio efetivo
- F: yaml 50 e Render 100 não mudam; o teto só rejeita `range` maior
- G: remover o campo Java de incremento se ficar morto; yaml/env ficam
- H: só a #93 neste branch; #85, #86, #87 e #90 ficam de fora, salvo o efeito de uma única query

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/93-recommendations-radius/plan.md` | Plano lean da #93 |
| `specs/93-recommendations-radius/checks.md` | Checks C1–C13 para `/speckit.verify` |
| `docs/obsidian/Sessions/2026-12-31-issue-93-recommendations-radius-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-93.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #93 entra em Active |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-66]]
- [[Modules/place]]
- [[Decisions/011-nearby-listing-bugs]]

## Próximo passo

Implementar o Landing numa sessão nova a partir de `specs/93-recommendations-radius/plan.md` e `checks.md`. Sem pull request nesta sessão de plano.
