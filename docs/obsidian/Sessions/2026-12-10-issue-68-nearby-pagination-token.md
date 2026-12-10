---
type: session
date: 2026-12-10
workitems: [ISSUE-68]
tags: [session, bug, place]
status: closed
parent_workitem: [[ISSUE-68]]
parent_session: none
---

# Session: Nearby pagination token

## Objetivo

Corrigir o cursor de `GET /v1/places` descrito em [[ISSUE-68]]. O alias `nextPageToken`/`nextTokenPage`, o `isSaved` e a seed V22 ficam em [[ISSUE-66]]. O fallback de URI do `ApiAccessTokenFilter` também fica lá: `getServletPath()` vazio no MockMvc já quebra três testes em `develop`, e este trabalho não altera o filtro.

## Links

- **Work Item**: [[ISSUE-68]]
- **Sessions Anteriores**: none
- **Módulos**: [[Modules/place]]

## Completado

- [x] Token novo amarrado a latitude/longitude arredondadas (4 casas), raio e tipo. Busca diferente devolve 400, não a página 1
- [x] Ids pendentes fora do raio são buscados de uma vez; se ainda não existem, o id fica no token
- [x] Cursor estável por distância e id, com sobras do Google limitadas à página atual
- [x] Retry com espera quando o `next_page_token` do Google ainda não vale
- [x] Token inválido, adulterado ou expirado responde 400
- [x] `PAGINATION_SECRET_KEY` obrigatório, sem o default `voy-pagination-secret-2024`
- [x] Busca e recomendações continuam no formato antigo do encoder

## Arquivos Modificados

| Arquivo | Mudança |
| --- | --- |
| `NearbyPaginationToken.java` | Cursor JSON assinado, com expiração e vínculo da busca |
| `GetNearbyPlacesService.java` | Paginação estável e retry do token do Google |
| `PaginationTokenEncoder.java` | Exige chave real |
| `ExceptionHandlerAdvice.java` | 400 para token inválido |
| `PlaceJpaRepository.java` | Desempate por `id` na ordenação |

## Próximos Passos

- [ ] Definir `PAGINATION_SECRET_KEY` em todo ambiente que sobe a API
- [ ] Não incluir o rename de `nextTokenPage` neste PR
