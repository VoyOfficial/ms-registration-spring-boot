---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-lean-plan]]
---

# Session: Issue 95 — lean-checks independente do plano

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/95-duplicate-places` em `0d95df1`. Conferir `plan.md` e `checks.md` contra a issue #95 e o código em `develop` @ `6fcf079`. Corrigir só artefatos de plano/checks. Sem código de produção, sem pull request.

## Completado

- [x] Issue #95, Work Item `ISSUE-95` e sessão do lean-plan lidos
- [x] Score atual, `persistPair`, `OwnBasePlaceMatcher`, `saveIfAbsent`, `CurationService.findExisting`, `resolveIncoming`, busca por nome, V21, `varchar(100)`, jobs e health do Render conferidos
- [x] Gaps reais fechados em `specs/95-duplicate-places/plan.md` e `checks.md` (D10–D12, C1–C14)
- [x] Sem código de produção

## Gaps

- Overlap de `google_types` em `establishment` / `point_of_interest` fundiria negócios distintos no mesmo número
- CEP `95670-000` podia ser lido como porta; ruas diferentes com o mesmo número não estavam no Criteria
- Os dois lados sem categoria e sem tipo específico fundiriam só pelo endereço
- `resolveIncoming` só persistia o vizinho de maior score de nome
- Cura com `ApplicationRunner` + `resolveOutstanding` completo pesa no free do Render e atrasa o health
- Busca por nome não filtra `merged_into_id`
- Reavaliar `KEPT_SEPARATE` sem gravar o `id` do candidato quebra o unique do par
- Prova Failsafe com `DuplicatePlacesDedupPostgresTest` não executa (`*IT` é o include padrão)
- C2 dependia de `DomainLaunchAreaNamingTest`, que não varre os nomes da fonte nem `infrastructure`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `specs/95-duplicate-places/plan.md` | Plano após lean-checks independente |
| `specs/95-duplicate-places/checks.md` | C1–C14 com provas executáveis |
| `docs/obsidian/Sessions/2026-12-31-issue-95-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-95.md` | Link da sessão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 95 ativa nesta branch |

## Próximo passo

Implementação numa janela nova. `/speckit.verify` só depois do código, numa sessão que não implementou. Sem pull request.
