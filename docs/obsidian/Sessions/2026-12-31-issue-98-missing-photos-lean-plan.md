---
type: session
date: 2026-12-31
workitems: [ISSUE-98]
tags: [session, bugfix, place, photos, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-98]]
parent_session: none
---

# Session: Issue 98 — lean-plan fotos ausentes nas listas

## Objetivo

Rodar `/speckit.lean-plan` para a #98 em `fix/98-missing-photos` a partir de `develop` @ `6fcf079`. Só o plano e os checks. Sem código de produção, sem `/speckit.tasks`, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #98 lida (sem comentários). QA de 31/12/2026 contra produção: recomendações 11/11 sem foto; discover em Canela 11/60 sem foto
- [x] Spec aceita `specs/67-v2-nearby-local-first/` lida; orçamento de foto da página atual permanece
- [x] Work Item `ISSUE-98` criado; não havia sessão anterior desta issue nem parent
- [x] `specs/98-missing-photos/plan.md` e `specs/98-missing-photos/checks.md` (C1–C14)
- [x] Decisões A–K adotadas de forma autônoma e registradas em Decisões acordadas
- [x] Commit `709075f` e push de `fix/98-missing-photos`

## Decisões técnicas

- Fill no GET da página atual, depois persistir; sem job noturno
- Details sem galeria para obter `photo_reference`; Google não descobre lugar
- Um consumo de quota por chamada Details ou Photo
- Fill de qualquer linha da página sem banner, não só `lastResort`
- V47 `photo_checked_at`; V1–V46 intactas
- `saveIfAbsent` grava foto em linha existente sem banner
- `photo` continua base64; #92 e #84 ficam fora desta branch

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/98-missing-photos/plan.md` | Plano lean da #98 |
| `specs/98-missing-photos/checks.md` | Checks C1–C14 para `/speckit.verify` |
| `docs/obsidian/Sessions/2026-12-31-issue-98-missing-photos-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-98.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #98 entra em Active |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-59]]
- [[2026-11-14-list-photo-size-limit]]
- [[Modules/place]]

## Próximo passo

Implementação numa sessão nova a partir de `specs/98-missing-photos/plan.md` e `checks.md`. Depois `/speckit.verify` numa sessão que não escreveu o código. Sem pull request neste passo.
