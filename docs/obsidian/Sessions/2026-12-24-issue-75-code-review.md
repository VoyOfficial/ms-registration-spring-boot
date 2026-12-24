---
type: session
date: 2026-12-24
workitems: [ISSUE-75]
tags: [session, auth, password, review]
status: in-progress
parent_workitem: [[ISSUE-75]]
parent_session: [[2026-12-24-issue-75-strong-password-policy]]
---

# Session: Issue 75 — revisão independente

## Objetivo

Revisar `feat/75-strong-password-policy` em `1bb6c8ad895a7bdefcc388d0d9550474b16bd52d` contra `origin/develop`, com a issue 75 como spec. Sem `plan.md`. Sem pull request.

## Completado

- [x] `6feeec8..1bb6c8a` altera só `docs/obsidian/`
- [x] Revisão em duas passagens: corretude/segurança e qualidade estrutural
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`: Surefire 563/0/0/0, Failsafe 39/0/0/2
- [x] ITs de login e bootstrap fraco rodaram no Postgres migrado pelo Flyway
- [x] Veredito: não CLEAN, 8/10, ressalvas. Nenhum achado High

## Achados

- Medium: `README.md` insere a política de senha no meio da tabela de variáveis de ambiente
- Low: falta IT de login com hash bcrypt de senha fraca já existente
- Low: a IT HTTP não cobre falta de minúscula
- Low: bootstrap avalia a política antes de ver se o admin já existe
- Low: falta `docs/changes/` da mudança de auth
- Warning: `UserRegistryService` e `CreateCuratorService` repetem o `ifPresent` que lança `WeakPasswordException`

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `docs/obsidian/Sessions/2026-12-24-issue-75-code-review.md` | Sessão desta revisão |
| `docs/obsidian/Work Items/Tasks/ISSUE-75.md` | Link da sessão de revisão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 75 aponta para esta sessão |

## Próximo passo

Corrigir a tabela do README. Sem pull request nesta sessão.
