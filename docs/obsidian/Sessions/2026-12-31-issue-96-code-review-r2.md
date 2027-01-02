---
type: session
date: 2026-12-31
workitems: [ISSUE-96]
tags: [session, place, flyway, review]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2026-12-31-issue-96-v47-test-helpers]]
---

# Session: Issue 96 — revisão independente da V47

## Objetivo

Revisar `fix/96-test-record` em `064f50edd75301c30ed4c82c842c0e6860a9e05b` contra `develop` `6fcf079`, em duas passagens. Sem editar código de produção. Sem comentário no PR.

## Completado

- [x] Diff completo contra `develop`: V47, testes Postgres, guard, specs e sessões
- [x] Casos alegados no rehome conferidos no Flyway 46→47: um filho recupera OSM e Tripadvisor; seed com drift que ainda segura o id some; sobrevivente GOOGLE com identidade V21 permanece
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 585/0/0/0, Failsafe 60/0/0/2
- [x] Veredito: CHANGES REQUESTED, 6/10. Dois High restantes
- [x] Commits posteriores `9740003` e `0f84d28` só gravam sessão; V47 em `0f84d28` é a mesma de `064f50ed`

## Achados

- High: a proteção do sobrevivente olha só um salto de `merged_into_id`. Cadeia seed → meio → raiz apaga a raiz que segura o id de teste
- High: rehome manda todo vínculo e o Tripadvisor do seed para o filho de menor id. Com dois filhos, o vínculo OSM vai para o filho errado e o mapeamento do outro some
- Medium: Tripadvisor que já era do seed é copiado para o filho real
- Medium: seed absorvido que ainda segura o id de teste não entra na seleção e fica oculto
- Medium: seed absorvido com identidade V21 alterada deixa de proteger o sobrevivente real

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `docs/obsidian/Sessions/2026-12-31-issue-96-code-review-r2.md` | Sessão desta revisão |
| `docs/obsidian/Work Items/Bugs/ISSUE-96.md` | Link desta sessão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 96 aponta para esta sessão |

## Próximo passo

Corrigir cadeia de merge e rehome com mais de um filho. Sem comentário no PR.
