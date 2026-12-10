---
type: session
workitems: [ISSUE-66]
date: 2026-12-10
status: closed
parent_workitem: [[ISSUE-66]]
parent_session: none
tags: [bugfix, place]
---

# ISSUE-66 - Nearby listing bugs

## Work Item

- Primary: [[ISSUE-66]]

## Contexto

Issue #66, lida no código de `develop` (`c61ed30`) e no app `voy-app-react-native` `develop` (`mapNearbyPlacesResponse.ts`). Três relatos. O redesenho do token continua na issue #68.

## O que foi feito

- Confirmado: o JSON saía só como `nextTokenPage` e o app lê só `nextPageToken`. A resposta agora manda os dois com o mesmo valor. O texto do token não mudou.
- Confirmado: `CurrentUserHelper` devolvia null. Continua null de propósito. O Bearer é o token compartilhado da API, não um usuário. `isSaved` nas recomendações segue o flag do domínio, que fica falso sem sessão.
- Confirmado: V21 grava `end_recommendation` como a data da migration mais um ano. V22 estende só os 11 ids do seed quando a janela ainda é a de um ano. O serviço mantém esses defaults visíveis depois que essa janela vence, sem ressuscitar campanha mais longa já encerrada.
- A suíte em `develop` já falhava `ApiAccessTokenFilterTest`: com PathPatternParser, `getServletPath()` vem vazio e o filtro deixava `/v1/**` passar. O filtro agora usa o request URI quando o servlet path está vazio. Isso não muda o token de paginação.

## Decisoes tecnicas

- [[Decisions/011-nearby-listing-bugs]]

## Arquivos modificados

- `src/main/java/br/voy/application/controller/response/NearbyPlacesResponse.java`
- `src/main/java/br/voy/application/util/CurrentUserHelper.java`
- `src/main/java/br/voy/domain/catalog/DefaultRecommendedPlaceCatalog.java`
- `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java`
- `src/main/resources/db/migration/V22__refresh_default_recommended_places.sql`
- `src/main/java/br/voy/infrastructure/config/security/ApiAccessTokenFilter.java`

## Proximos passos

- App: nenhuma mudança obrigatória para "carregar mais"; ele já lê `nextPageToken`. Quando existir login, implementar `CurrentUserPort` com o usuário autenticado e passar `isSaved` também em nearby e search. Não mandar user id solto no cliente.
- Issue #68 segue dona do formato do token.
