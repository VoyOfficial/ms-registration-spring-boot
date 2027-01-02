---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, recommendations, flyway, lean-plan]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: none
---

# Session: Issue 96 — lean-plan registro de teste Space Adventure Canela

## Objetivo

Rodar `/speckit.lean-plan` para a #96 em `fix/96-test-record` a partir de `develop` @ `6fcf079`. Só o plano. Sem código de produção, sem `/speckit.implement`, sem pull request.

## Completado

- [x] Issue #96 lida (sem comentários). QA 31/12/2026, produção, `develop` @ `6fcf079`
- [x] Origem: seed Flyway V21 linha 93; V22 linha 24 alonga a janela. Não é teste no banco de produção nem insert manual
- [x] `specs/96-test-record/plan.md` e `checks.md` (C1–C12)
- [x] Decisões A–H adotadas (DELETE, FKs, guard Flyway, fixtures de teste intactas)
- [x] Work Item `ISSUE-96` criado; não havia sessão anterior desta issue
- [ ] Commit e push só dos artefatos de plano

## Decisões adotadas

- A1: DELETE da linha, não desativar nem trocar o id
- B1: apagar FKs sem cascade antes do lugar
- C1: guard em migration Flyway nova; sem filtro em runtime
- D1: fixtures `src/test` mantêm o id sintético
- E1: V47 agora, renumerar antes do merge se preciso
- F1: só o id com `Test`; os outros dez seeds da V21 ficam
- G1: não truncar `discover_snapshot`
- H1: não implementar #84 nem #97

## Overlap

- #84: detalhe do id falha porque o serviço só chama o Google; esta issue só tira o id da lista
- #97: outro registro na busca
- #93/#98: mesmo endpoint de recomendações; esta issue não edita o serviço

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/96-test-record/plan.md` | Plano lean da #96 |
| `specs/96-test-record/checks.md` | Checks C1–C12 |
| `docs/obsidian/Sessions/2026-12-31-issue-96-lean-plan.md` | Sessão deste plano |
| `docs/obsidian/Work Items/Bugs/ISSUE-96.md` | Work Item novo |
| `docs/obsidian/CURRENT_WORK.md` | #96 entra em Active |

## Relacionado

- [[ISSUE-50]]
- [[ISSUE-66]]
- [[Decisions/011-nearby-listing-bugs]]

## Próximo passo

Implementação numa sessão nova com `/speckit.lean-checks`. Sem pull request.
