---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: none
---

# Session: Issue 95 — lean-plan de duplicata por nome em outro idioma

## Objetivo

Rodar `/speckit.lean-plan` para a #95 em `fix/95-duplicate-places` a partir de `develop` @ `6fcf079`. Só o plano. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #95 lida (sem comentários). QA 31/12/2026: discover devolve `"Fonte do Amor Eterno"` (id 3) e `"Eternal Love Fountain"` (id 33) no mesmo endereço.
- [x] Spec `specs/67-v2-nearby-local-first/` (dedup: score ≥ 0,85 funde; matcher por nome normalizado na caixa de 50 m).
- [x] Score atual do par ~0,60 (similaridade de nome ~0,19) ⇒ `SEPARATE`.
- [x] `specs/95-duplicate-places/plan.md` e `checks.md` (C1–C14). Decisões D1–D9 adotadas.
- [x] Work Item `ISSUE-95` criado; não havia sessão anterior desta issue.

## Decisões adotadas

- D1: endereço com número + ≤ 50 m + categoria/`google_types` compatíveis ⇒ auto-merge
- D2: categoria em branco não bloqueia; tipos Google disjuntos bloqueiam
- D3: normalizar endereço e exigir número de porta
- D4: reavaliar só `KEPT_SEPARATE` automático
- D5: curar na subida, independente dos jobs
- D6: matcher de endereço no `findExisting`, inclusive `GOOGLE`; preservar nome gravado
- D7: sem migration
- D8: sobrevivente mantém o nome do menor id
- D9: raio de 50 m

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/95-duplicate-places/plan.md` | Plano lean da #95 |
| `specs/95-duplicate-places/checks.md` | Checks C1–C14 para `/speckit.verify` |
| `docs/obsidian/Sessions/2026-12-31-issue-95-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-95.md` | Work Item novo |

## Próximo passo

Revisão humana. Implementação numa janela nova com `/speckit.lean-checks`. Sem PR nesta sessão.
