---
type: session
date: 2027-01-01
workitems: [ISSUE-96]
tags: [session, place, flyway, review]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2027-01-01-issue-96-config-template-review]]
---

# Session: Issue 96 — revisão independente da V47 (rodada 7)

## Objetivo

Revisar `fix/96-test-record` em `91eee7eedf8cce4db8e05980debbb847d1fb7ff9` contra `develop` `6fcf079`, em duas passagens. Sem editar código de produção. Sem comentário no PR.

## Completado

- [x] Diff completo contra `develop`: V47, testes Postgres/HTTP, guard, specs e sessões
- [x] High anterior fechado: a V47 só apaga a seed intacta, não absorvida, com identidade V21 completa e sem linha absorvida
- [x] Probes no Flyway 46→47: seed intacta some; seed derivada nas coordenadas deixa o sobrevivente publicado; detentor real solto permanece; seed com filho absorvido permanece publicada
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 598/0/0/0, Failsafe 60/0/0/2
- [x] Veredito: APPROVE, 8/10. High 0. Nenhuma linha real é aposentada, apagada ou reatribuída
- [x] Commits posteriores `94c2c115` a `45499b48` só gravam sessão; V47 em `45499b48` é a mesma de `91eee7ee`

## Achados

- Medium: seed absorvida continua `PUBLISHED` sem o id de teste. Trade-off aceito da regra conservadora
- Medium: gêmeo com identidade V21 completa, sem filhos e sem outro vínculo, pode ser apagado se a seed original já saiu
- Low: `specs/96-test-record/plan.md` ainda descreve seed absorvida aposentada e filho solto

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `docs/obsidian/Sessions/2027-01-01-issue-96-code-review-r7.md` | Sessão desta revisão |
| `docs/obsidian/Work Items/Bugs/ISSUE-96.md` | Link desta sessão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 96 aponta para esta sessão |

## Próximo passo

Revisão humana e merge de PR #103. Sem comentário no PR. Sem merge nesta sessão.
