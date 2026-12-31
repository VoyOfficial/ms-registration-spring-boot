---
type: session
date: 2026-12-31
workitems: [ISSUE-91]
tags: [session, place, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-91]]
parent_session: none
---

# Session: Issue 91 — lean-plan overflow de nome de lugar

## Objetivo

Rodar `/speckit.lean-plan` para a #91 em `fix/91-place-name-length` a partir de `develop` @ `6fcf079`. Só o plano e os checks. Sem código de produção, sem pull request.

## Completado

- [x] Issue #91 lida (sem comentários, sem parent). QA 31/12/2026, produção, `develop` @ `6fcf079`
- [x] Work Item `ISSUE-91` criado; não havia sessão anterior
- [x] Inventário das colunas de texto de `place` alimentadas pelo Google
- [x] `specs/91-place-name-length/plan.md` e `checks.md` (C1–C12)
- [x] Decisões A–G adotadas

## Decisões adotadas

- A: alargar a coluna e gravar o nome completo; não truncar em 50
- B: `name varchar(255)`
- C: alargar também `address`, `city`, `contact` para 255 e `google_types` para `TEXT`
- D: `PlaceRowDefaults` sobe para 255; clip só como rede
- E: curadoria HTTP continua `@Size(max = 50)`
- F: matcher aceita prefixo histórico de 50 caracteres
- G: migration `V47__widen_place_google_text.sql`, renumerar antes do merge se preciso

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/91-place-name-length/plan.md` | Plano lean da #91 |
| `specs/91-place-name-length/checks.md` | Checks C1–C12 |
| `docs/obsidian/Sessions/2026-12-31-issue-91-place-name-length-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-91.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | Active aponta a #91 |
