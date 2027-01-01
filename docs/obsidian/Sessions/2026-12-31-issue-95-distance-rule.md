---
type: session
date: 2026-12-31
workitems: [ISSUE-95]
tags: [session, place, dedup, review]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-review-fixes-r3]]
---

# Session: Issue 95 — teto de distância do par real

## Objetivo

O par da issue fica a ~96 m. A regra de 50 m não fundiria as linhas gravadas. Ajuste genérico do teto, sem pull request e sem `/speckit.verify`.

## Completado

- [x] Semente V21 em `-29.37855, -50.8744`; geometry Google persistida em `-29.3794017, -50.8742479`; distância 95,84 m
- [x] Rua e porta iguais com tipo específico compatível usam `address-exact-match-meters=150`
- [x] Sem tipo específico o teto continua 50 m
- [x] Heal IT funde a semente com o gêmeo nas coordenadas reais
- [x] Tipos genéricos a 96 m, mesmo endereço além de 150 m e portas diferentes a 30 m permanecem separados
- [x] Ruas diferentes a 96 m e tipos específicos incompatíveis a 96 m permanecem separados
- [x] `./mvnw clean verify` verde: Surefire 602/0/0/0, Failsafe 75/0/0/2

## Próximo passo

Nova verificação independente. Sem pull request.
