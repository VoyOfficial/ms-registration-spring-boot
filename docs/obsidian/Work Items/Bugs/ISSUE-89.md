---
type: workitem
id: ISSUE-89
title: Dedup resolve devolve 422 em erro de validação
status: in-progress
date: 2026-12-31
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/89
tags: [bug, place, dedup]
---

# ISSUE-89 — Dedup resolve devolve 422 em erro de validação

GitHub deste repositório: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/89

O arquivo `docs/obsidian/Work Items/Tasks/ISSUE-89.md` descreve outra issue (`voy-app-react-native#89`, saved places).

## Objetivo

`POST /v1/admin/places/dedup/{id}/resolve` com corpo inválido responde **422**, como as outras rotas de autenticação e curadoria.

## Sessions

- [[2026-12-31-issue-89-dedup-422-lean-plan]]
- [[2026-12-31-issue-89-dedup-422-lean-checks]]
- [[2026-12-31-issue-89-dedup-422-implement]]
- [[2026-12-31-issue-89-dedup-422-fix-r1]]
- [[2027-01-01-issue-89-dedup-422-lean-checks]]

## Modulos

- [[Modules/place]]

## Relacionado

- GitHub #88 (auth antes da validação)
