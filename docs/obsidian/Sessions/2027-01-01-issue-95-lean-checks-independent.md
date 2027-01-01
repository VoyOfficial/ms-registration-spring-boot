---
type: session
date: 2027-01-01
workitems: [ISSUE-95]
tags: [session, place, dedup, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-95]]
parent_session: [[2026-12-31-issue-95-distance-rule]]
---

# Session: Issue 95 — lean-checks independente após o teto de 150 m

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/95-duplicate-places` em `69e5c48`, contra `develop` @ `6fcf079`. Conferir spec, plano, checks e provas, inclusive `voy.places.dedup.address-exact-match-meters=150` só com rua e número iguais e tipos específicos compatíveis. Fechar o Low do review: núcleo igual sem tipo de logradouro. Sem pull request.

## Completado

- [x] C1–C14 conferidos; regra de 150 m permanece com tipo específico em pelo menos um lado
- [x] `PlaceAddressNormalizer.streetIdentity` aceita núcleo igual sem tipo de logradouro nos dois lados
- [x] Persistência, matcher e curadoria provados a ~96 m com semente sem tipo e gêmeo com tipo específico
- [x] Plano, checks e tasks alinhados ao teto de 150 m
- [x] Helpers de teste para o gate jscpd do push (limiar 7%)
- [x] `./mvnw clean verify` com `IT_DATASOURCE_*`: Surefire 610/0/0/0, Failsafe 78/0/0/2
- [x] Commits `c36a2566` e `b3d49646` no branch; HEAD `b3d49646`

## Arquivos

| Arquivo | Mudanca |
| --- | --- |
| `PlaceAddressNormalizer` | Núcleo igual sem tipo de logradouro |
| `PlaceAddressNormalizerTest` | `Borges de Medeiros, 2659` casa consigo |
| `PublishedPlaceAddressMatcherTest` | 96 m com tipo específico; só categoria não casa |
| `PlacePersistServiceTest` | Upsert e `saveIfAbsent` a 96 m |
| `CurationServiceTest` | Curadoria a 96 m |
| `DuplicatePlacesDedupIT` | Upsert e curadoria a 96 m no Postgres |
| `specs/95-duplicate-places/*` | Plano, checks e tasks |
| `docs/obsidian/CURRENT_WORK.md` | Issue 95 ativa neste HEAD |

## Próximo passo

Revisão independente em [[2027-01-01-issue-95-review-r4]]: APPROVE de `b3d49646`. `/speckit.verify` numa sessão que não implementou este código. Sem pull request.
