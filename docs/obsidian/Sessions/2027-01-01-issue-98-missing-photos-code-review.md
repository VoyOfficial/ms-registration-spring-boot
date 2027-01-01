---
type: session
date: 2027-01-01
workitems: [ISSUE-98]
tags: [session, bugfix, place, photos, review]
status: in-progress
parent_workitem: [[ISSUE-98]]
parent_session: [[2027-01-01-issue-98-missing-photos-verify]]
---

# Session: Issue 98 — revisão independente da rodada 1

## Objetivo

Revisar `fix/98-missing-photos` em `82cf5c366ad11191fadb46abb399f9c6e02b42c7` contra `develop` `6fcf079`, com `specs/98-missing-photos/` e a issue #98. Sessão que não implementou o código. Sem pull request.

## Completado

- [x] Revisão em duas passagens: corretude/segurança e qualidade estrutural
- [x] Achados da revisão de `62c4eb2` conferidos no HEAD `82cf5c3`
- [x] High do carimbo em falha engolida da Photo fechado: timeout e IO sobem e não gravam `photo_checked_at`
- [x] Um pool de foto; `attachPhotos` delega ao `ListPhotoFillService`; `pageFrozen` preenche a página uma vez
- [x] Provas Postgres de C3, C8 e C9; timeout/IO da Photo no client e no adapter
- [x] `./mvnw clean verify` verde com `IT_DATASOURCE_*`: Surefire 613/0/0/0, Failsafe 60/0/0/2
- [x] Veredito: APPROVE, 8.5/10. Nenhum achado High

## Achados

- Medium: HTTP 400/404 da Photo vira `ListPhotoFetchException` e não carimba `photo_checked_at`; o GET seguinte retenta e consome quota
- Low: `checks.md` C8/C9 ainda lista as provas antigas
- Low: falta prova direta de timeout em `fetchListPhoto` (o stall cobre `downloadPhoto`)
- Low: testes de timeout usam `@Order(Integer.MAX_VALUE)` por causa do fill em fundo
- Warning: `attachPhotos` ficou só nos testes
- Warning: recomendações ainda injetam o fill com `required = false`

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `docs/obsidian/Sessions/2027-01-01-issue-98-missing-photos-code-review.md` | Sessão desta revisão |
| `docs/obsidian/Work Items/Bugs/ISSUE-98.md` | Link da sessão de revisão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 98 aponta para esta sessão |

## Relacionado

- [[ISSUE-67]]
- [[ISSUE-98]]
- [[Modules/place]]
- [[2026-12-31-issue-98-missing-photos-implement]]
- [[2027-01-01-issue-98-missing-photos-fix-round-1]]
- [[2027-01-01-issue-98-missing-photos-verify]]

## Próximo passo

O Medium da referência inválida permanente pode ir num follow-up. Sem pull request nesta sessão.
