---
type: workitem
id: ISSUE-68
title: Token de paginação de lugares próximos
status: closed
date: 2026-12-10
github: https://github.com/VoyOfficial/ms-registration-spring-boot/issues/68
tags: [bug, place, pagination]
---

# ISSUE-68 — Token de paginação de lugares próximos

## Objetivo

`GET /v1/places` continua a página sem pular lugares quando a busca muda, sem reutilizar o `next_page_token` do Google com outras coordenadas, e sem aceitar token inválido, adulterado ou expirado.

## Sessions

- [[2026-12-10-issue-68-nearby-pagination-token]]

## Modulos

- [[Modules/place]]

## Relacionado

- [[ISSUE-66]]
