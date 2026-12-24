---
type: session
date: 2026-12-21
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-67]]
parent_session: [[2026-12-21-issue-67-lean-checks-native-extracts]]
---

# Session: Issue 67 — lean-checks curator is_chain

## Objetivo

Rodar `/speckit.lean-checks` de novo na V2 e fechar o furo de `is_chain`: a curadoria nao pode gravar esse campo.

## Completado

- [x] C1–C16 reexecutados contra o plano e o schema Flyway
- [x] `CurationService` ignora `chain` no create do curador e preserva o valor da ingestao no vinculo
- [x] Prova em `CurationServiceTest` e `IsChainIngestionPostgresTest`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `CurationService` | Create do curador grava `is_chain=false` |
| `CurationServiceTest` / `IsChainIngestionPostgresTest` | Curador nao altera `is_chain` |
| `checks.md` | C6 cita `CurationServiceTest` |

## Proximo passo

`/speckit.verify` numa sessao independente. Sem pull request.
