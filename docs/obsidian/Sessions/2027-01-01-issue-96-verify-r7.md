---
type: session
date: 2027-01-01
workitems: [ISSUE-96]
tags: [session, place, flyway, verify]
status: in-progress
parent_workitem: [[ISSUE-96]]
parent_session: [[2027-01-01-issue-96-lean-checks]]
---

# Session: Issue 96 — verify independente da rodada 7

## Objetivo

Registrar o `/speckit.verify` independente e somente leitura de `fix/96-test-record` em `91eee7ee` contra `develop` `6fcf079`, e o estado da branch depois dos commits seguintes. Sem editar código de produção. Sem comentário no PR.

## Completado

- [x] HEAD conferido na verificação: `91eee7eedf8cce4db8e05980debbb847d1fb7ff9`
- [x] Bancos de IT recriados por checksum antigo da V47 (`-1338378185`); checksum atual `-282239183`
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 598/0/0/0, Failsafe 60/0/0/2, BUILD SUCCESS
- [x] Provas nomeadas: migration 18/0, HTTP 4/0, guard 1/0
- [x] Veredito em `91eee7ee`: FAIL. C1–C12 e C16–C22 passam. C13, C14 e C15 falham
- [x] HEAD atual conferido depois: `adbe33c2` alinha C13–C15, plano, tasks e os nomes das provas à regra conservadora

## Achados

- Em `91eee7ee`, C13 pedia aposentar a seed absorvida. `v47KeepsSurvivorThatInheritedTestGoogleId` afirmava seed `PUBLISHED`
- Em `91eee7ee`, C14 pedia aposentar a seed, soltar os filhos e tirar Space Adventure Canela das listas. As provas afirmavam seed `PUBLISHED` e filhos ainda absorvidos
- Em `91eee7ee`, C15 pedia aposentar a seed absorvida que ainda segura o id. `v47HidesMergedSeedStillHoldingTestGoogleId` afirmava seed `PUBLISHED`
- Commits `94c2c115` a `1ddd48e9` só gravam sessão. V47 em `1ddd48e9` é a mesma de `91eee7ee`
- `adbe33c2` reescreve C13–C15: com linha absorvida a seed fica `PUBLISHED` e só o id de teste some. Três métodos `Hides` viram `KeepsPublished`. Esta sessão não reexecutou `/speckit.verify` nesse HEAD

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `docs/obsidian/Sessions/2027-01-01-issue-96-verify-r7.md` | Sessão desta verificação |
| `docs/obsidian/Work Items/Bugs/ISSUE-96.md` | Link desta sessão |
| `docs/obsidian/CURRENT_WORK.md` | Issue 96 aponta para esta sessão |

## Próximo passo

`/speckit.verify` independente no HEAD atual, depois do alinhamento de C13–C15. Sem comentário no PR. Sem merge nesta sessão.
