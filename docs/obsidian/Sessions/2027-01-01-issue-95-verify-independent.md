---
type: session
date: 2027-01-01
workitems: [ISSUE-95]
tags: [session, place, dedup, verify]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2027-01-01-issue-95-review-r4]]
---

# Session: Issue 95 — `/speckit.verify` independente

## Objetivo

Rodar `/speckit.verify` numa sessão que não implementou o código, em `fix/95-duplicate-places`, contra `develop` @ `6fcf079`. Somente leitura nas rodadas de verify: sem PR, sem merge, sem comentário no GitHub.

## Completado

- [x] Verify em `d87fab97` / `ce49dc4d`: FAIL. C10 fundia os dois lados sem categoria e sem tipo específico; C3 tratava tipos genéricos como overlap.
- [x] Verify em `c0a522f5`: FAIL. `PlaceAddressNormalizer.core` descartava tokens com menos de 4 letras; `Rua Sao Pedro` casava com `Rua Pedro`.
- [x] Verify em `69e5c48a`: PASS. Tokens curtos e títulos mantidos; teto de 150 m com tipo específico; par real a 95,84 m. Surefire 602/0/0/0, Failsafe 75/0/0/2.
- [x] Verify em `b3d49646`: PASS. Núcleo igual casa sem tipo de logradouro; `Borges de Medeiros, 2659` casa consigo; `Gramado, 100` não casa. Provas a ~96 m no matcher, upsert, `saveIfAbsent`, curadoria e IT. Surefire 610/0/0/0, Failsafe 78/0/0/2. C1–C14 cobertos.
- [x] Flyway dos ITs até V46; sem V47. Sem recriar bancos: checksum de V47 não bloqueou.

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `docs/obsidian/Sessions/2027-01-01-issue-95-verify-independent.md` | Sessão deste verify independente |
| `docs/obsidian/Work Items/Bugs/ISSUE-95.md` | Link da sessão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 95 ativa após o verify PASS em `b3d49646` |

## Próximo passo

Revisão humana. Sem pull request nesta sessão.
