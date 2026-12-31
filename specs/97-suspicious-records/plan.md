# Registro suspeito na busca: confiança mínima da nota e colapso genérico de duplicata (Issue #97)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #97 (QA 31/12/2026 contra produção no Render, `develop` @6fcf079). Spec de contexto: `specs/67-v2-nearby-local-first/`. Sem comentários na issue. Sem Work Item `ISSUE-97`. Sem sessão anterior desta issue. Sem `.graphify/GRAPH_REPORT.md`.
> Branch: `fix/97-suspicious-records`. Slug: `specs/97-suspicious-records/plan.md`.
> Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Marlon pediu execução autônoma: cada ponto em aberto lista 2–3 opções, a recomendação é adotada e fica em **Decisões acordadas**.
> Este passo é só plano. Sem código de produção. Sem `/speckit.tasks`. Sem `/speckit.implement`. Sem pull request.

## Problem

Quem sofre: quem busca lugar pelo app. No QA, `POST /v1/places/search` com o termo `cafe` em Gramado (`-29.3746`, `-50.8764`) devolveu, no 20º lugar, **"Café da banca"** com nota **5,0** e **2** avaliações, a **0,005 km** do ponto. O 19º é **"Café da Banca"**, nota 4,5 com **1.316** avaliações, que parece o lugar real. A suspeita de registro fantasma é opinião do QA, ainda não confirmada.

O que falha hoje, de forma genérica (não só neste par):

- `SearchPlacesService.comparatorFor` em `Mais avaliados` ordena só por `Place.rating` decrescente. Uma nota 5,0 com 2 avaliações ganha de 4,5 com 1.316.
- A ordenação padrão (`Mais próximo`) não usa a nota, mas um registro quase coincidente com o ponto consultado sobe só por estar perto.
- `findPlacesByNameContaining` chama `findByNameContainingIgnoreCase` sem filtrar `visibility`, `merged_into_id` nem `permanently_closed`. A busca também não chama `HardExclusionPolicy`.
- `SearchPlacesService.persistGooglePlaces` grava com `PlacePersistService.saveIfAbsent`, que só olha `googlePlaceId`. Dois IDs Google distintos com o mesmo nome normalizado a poucos metros viram duas linhas. `OwnBasePlaceMatcher` ignora candidato com `origin = GOOGLE`, então o casamento da base própria não junta dois hits Google.
- `PlaceNameNormalizer.sameName("Café da banca", "Café da Banca")` já é verdadeiro: o par do QA é o mesmo `matchKey` (`cafe da banca`).

Verdade desejada: a busca aplica **regras genéricas**, iguais para qualquer destino e qualquer nome. Nota com poucas avaliações não pesa em `Mais avaliados`. Duplicata de mesmo nome normalizado dentro de 50 m aparece uma vez, ficando o registro de maior volume de avaliações. Nada exige ação manual por lugar, por destino ou pelo nome "Café da banca". A linha continua no banco; a lista é que deixa de repetir o par.

## Flow

1. Cliente chama `POST /api/registration/v1/places/search?place&latitude&longitude&nextPageToken` com corpo opcional `{ "types", "ordination" }`. Contrato de query da #54 permanece. Token de API, quando `REQUIRE_API_TOKEN=true`, continua no filtro.
2. `PlaceController` valida `place`, `latitude` e `longitude` como hoje (ausência → **400**) e chama `SearchPlacesUseCase`.
3. `SearchPlacesService` lê o banco por trecho de nome, aplica tipos e o raio duro de 5 km, depois:
   - descarta o que `HardExclusionPolicy` já exclui nas outras listas (`PENDING_REVIEW`, `merged_into_id` preenchido, fechado permanente, coordenada inválida);
   - colapsa o conjunto restante com `SearchDuplicateCollapser` (decisão B);
   - ordena com a confiança da decisão A.
4. Página incompleta dispara `GooglePlacesPort.textSearch` como hoje. Cada hit Google passa pelo mesmo filtro de exclusão, pelo mesmo colapso contra o que já está na página e no banco elegível, e só então entra. Persistência: se o hit casa com sobrevivente já publicado (mesmo `matchKey`, ≤ 50 m), **não** chama `saveIfAbsent` para criar segunda linha; se não casa, grava como hoje.
5. A página é reordenada com o mesmo comparador e o `nextPageToken` HMAC segue o formato atual. Este plano **não** corrige a ordem global entre páginas (#94) nem o token inválido aceito como primeira página (#86).
6. Respostas: itens → **200** `NearbyPlacesResponse`; zero itens na 1ª página → **204**; página seguinte vazia → **200** `{ places: [], nextPageToken: null }`; parâmetro inválido → **400**. Sem status novo. Sem chave i18n nova.

## Impact

**Muda**

- `Mais avaliados` só usa a nota quando `userRatingsTotal` ≥ mínimo configurável (default 10). Abaixo disso a nota não ranqueia; o desempate é distância.
- A busca deixa de devolver dois publicados com o mesmo nome normalizado a ≤ 50 m; fica o de maior `userRatingsTotal`, depois maior nota confiante, depois menor `id`.
- Hit Google da busca que casa com sobrevivente publicado no mesmo critério não cria linha nova.
- A busca passa a aplicar `HardExclusionPolicy`, alinhada a nearby/discover/recommendations.
- `rating` e `userRatingsTotal` continuam no JSON como estão gravados (decisão C).

**Não muda**

- Contrato HTTP da busca (query `place`/`latitude`/`longitude`/`nextPageToken`, body `types`/`ordination`, 200/204/400, raio 5 km, página 20).
- Ordenação `Mais comentados` (continua `userRatingsTotal` desc) e `Mais próximo` (continua distância), salvo o colapso que tira a duplicata da lista.
- Nearby, discover, recommendations, LocalScore, `is_local`, filtro de tipo de visita, seed V21/V22.
- Migrations V1–V46. Esta issue não precisa de schema novo.
- Fusão persistida, fila `place_dedup_candidate`, `POST /v1/admin/places/dedup/{id}/resolve`.
- App mobile. Nomes de lugar hardcoded. Qualquer lista manual.

**Sobreposição com as irmãs #80–#99** (cada uma na própria branch; este plano não as implementa)

| Issue | Relação com a #97 |
| --- | --- |
| #80 local-first | Ranking de discover/nearby por LocalScore, redes e zonas. A #97 **não** mexe em `LocalRelevanceComparator`, `LocalScoreCalculator` nem `voy.places.v2.nearby-enabled`. |
| #81 base própria vazia | Jobs/OSM. Fora. |
| #82 nearby só por distância | Flag V2 do nearby. Fora. |
| #86 token inválido em search/recommendations | A #97 não altera `decodePagination`. |
| #91 `varchar(50)` no nome | Schema de nome. Fora. Se no merge a #91 criar V47, a #97 continua sem migration. |
| #92 busca chama Google e fotos de novo | Híbrido DB+Google. A #97 mantém a chamada atual; só filtra/colapsa o que já voltou. |
| #94 página 2 reinicia distância | Paginação da busca. A #97 não reescreve o cursor. |
| #95 duplicata discover PT/EN | Nomes diferentes, mesmo endereço. O colapso da #97 exige o mesmo `matchKey`; **não** resolve "Fonte do Amor Eterno" / "Eternal Love Fountain". |
| #96 seed `ChIJSpaceAdvCanelaTest01` | Migration nova para desativar um id de teste. A #97 **não** apaga nem desativa linha por `googlePlaceId` ou nome. Se #96 tomar V47, a #97 segue sem migration. |
| Demais (#83–#85, #87–#90, #93, #98, #99) | Login, fotos, recomendações, validação. Sem overlap de Landing. |

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `SearchPlacesUseCase` / `SearchPlacesService` | **Editar** — exclusão, colapso, comparador confiante, persistência sem duplicar Google |
| `PlaceSearchOrdination` | **Reuso** |
| `PlaceNameNormalizer.sameName` / `matchKey` | **Reuso** — "Café da banca" = "Café da Banca" |
| `GeoCalculator.haversineKm` | **Reuso** — teto 50 m, o mesmo da #67 |
| `HardExclusionPolicy` | **Reuso** — a busca passa a chamar `isExcluded` |
| `OwnBasePlaceMatcher` | **Não reusar para o colapso Google–Google** — ignora `origin = GOOGLE`. A regra de 50 m e nome normalizado é a mesma ideia, aplicada a qualquer origem publicada |
| `EntityResolutionService` | **Reuso de limiar espacial** (≤ 30–50 m já pontua distância alta). Sem disparar o job nem gravar fusão nesta issue |
| `PlacePersistService.saveIfAbsent` | **Reuso** — continua o insert quando não há sobrevivente; a busca consulta o colapso **antes** de gravar |
| `PlaceRepository.findPlacesByNameContaining` | **Reuso** da query; o filtro de visibilidade fica no serviço via `HardExclusionPolicy`, sem mudar a assinatura |
| `PlaceResponse` / `NearbyPlacesResponse` | **Reuso** — `rating` e `userRatingsTotal` intactos |
| `SearchDuplicateCollapser` | **Criar** em `domain.service` — agrupa por `matchKey` + 50 m e escolhe o sobrevivente |
| `SearchRatingConfidence` (ou métodos no collapser/serviço) | **Criar** regra única: nota ranqueável sse `userRatingsTotal >= min` |
| `SearchRatingProperties` | **Criar** em `infrastructure.config`, prefixo `voy.places.search` |
| Flyway | **Nenhuma** migration. V1–V46 intactas. Sem V47 nesta issue |

Busca de reuso: não há mínimo de avaliações nem colapso na busca. O 50 m e o `matchKey` já existem no matcher e no dedup da #67.

## Surface

Contexto: `/api/registration`.

**`POST /v1/places/search`**

| Item | Contrato |
| --- | --- |
| Query | `place` (obrigatório), `latitude`, `longitude`, `nextPageToken` opcional — iguais à #54 |
| Body | `{ "types": [...], "ordination": "Mais avaliados" \| "Mais comentados" \| "Mais próximo" }` |
| 200 | `NearbyPlacesResponse` com `PlaceResponse` (`rating`, `userRatingsTotal` como hoje) |
| 204 | 1ª página sem itens |
| 400 | parâmetro obrigatório ausente |

Nenhum campo novo. Nenhuma chave i18n nova. OpenAPI da busca ganha na descrição de `ordination` que `Mais avaliados` ignora nota abaixo do mínimo de avaliações; o path e os status não mudam.

Propriedades:

```yaml
voy:
  places:
    search:
      min-ratings-for-rank: ${VOY_PLACES_SEARCH_MIN_RATINGS_FOR_RANK:10}
      duplicate-radius-meters: ${VOY_PLACES_SEARCH_DUPLICATE_RADIUS_METERS:50}
```

Sem segredo. Sem flag por destino.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `service/SearchPlacesService.java` — exclusão dura, colapso antes de ordenar/paginar, comparador de `Mais avaliados` com confiança, persistência Google só quando o colapso não acha sobrevivente
- `service/SearchDuplicateCollapser.java` — **criar**; entra qualquer origem publicada; agrupa `sameName` + distância ≤ raio; sobrevivente = maior `userRatingsTotal` (nulo = 0), empate maior nota, empate menor `id`
- `service/SearchRatingConfidence.java` — **criar**; `eligible(place, minRatings)` verdadeiro só com `userRatingsTotal != null && userRatingsTotal >= minRatings` e `rating != null`
- `service/HardExclusionPolicy.java` — **reuso**, sem mudar as regras da #67

**application**

- `controller/PlaceController.java` — só a descrição OpenAPI de `ordination`, se o smoke exigir o texto novo
- Sem DTO novo. Sem advice novo.

**infrastructure**

- `config/SearchPlacesProperties.java` — **criar** (`min-ratings-for-rank`, `duplicate-radius-meters`)
- `resources/application.yaml` — defaults acima
- Flyway: nenhum arquivo

**docs** (na implementação, não neste plano)

- `docs/changes/2026-12-31-search-suspicious-records.md` — regra de confiança, colapso e o que não muda no contrato

**testes** (Postgres real + Flyway via `PostgresItSupport` / `NearbyV2PostgresSupport` e `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham a issue)

- `SearchRatingConfidenceTest` — 9 avaliações inelegível; 10 elegível; nulo inelegível; nota nula inelegível
- `SearchDuplicateCollapserTest` — "Café da banca" e "Café da Banca" a 5 m viram um; 51 m permanecem dois; nomes diferentes a 5 m permanecem dois; sobrevivente é o de 1.316 avaliações; empate de volume fica o menor `id`; origem GOOGLE entra no grupo
- `SearchPlacesServiceTest` — `Mais avaliados` com 5,0/2 atrás de 4,5/1316; `Mais comentados` e `Mais próximo` inalterados na ordem relativa dos sobreviventes; `PENDING_REVIEW` / `merged_into_id` / fechado somem; hit Google duplicado não chama `saveIfAbsent`
- `SearchPlacesServiceTest.mustOrderByMostRated` — o fixture atual (`High` 4,9 com 10 avaliações) continua High > Mid > Low com mínimo 10
- `SearchSuspiciousRecordsHttpPostgresTest` — HTTP + Postgres migrado: par do QA some para um item (o de 1.316); `Mais avaliados` não põe 5,0/2 na frente de 4,5/1316; mínimo lido da propriedade; linha duplicada **permanece** no banco; `./mvnw` no schema Flyway até V46
- `SearchPlacesRadiusIntegrationTest` — raio 5 km continua
- `PlaceSearchControllerTest` — 200/204/400
- `OpenApiDocsSmokeTest` — path `/v1/places/search` segue documentado
- `ArchitectureFitnessTest` verde
- `./mvnw clean verify` verde

**fora do Landing**

- Qualquer arquivo de LocalScore, discover, nearby V2, recommendations, jobs, ingestão OSM/FSQ/Cadastur
- `V21`/`V22` e qualquer delete/disable de `ChIJSpaceAdvCanelaTest01` (#96)
- `PlacePersistService` / `OwnBasePlaceMatcher` / `EntityResolutionService` (não mudar o matcher global nem fundir no banco)
- `PaginationTokenEncoder` (#86, #94)
- Edição de V1–V46; criação de V47 nesta issue
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Nome de lugar, `googlePlaceId` ou coordenada de Gramado no código de produção

## Criteria

1. Com `ordination = Mais avaliados`, um lugar com `userRatingsTotal` abaixo de `voy.places.search.min-ratings-for-rank` (default 10) não fica à frente de um lugar com nota menor e volume no mínimo, só porque a nota crua é maior. Caso do QA: 4,5/1316 vem antes de 5,0/2.
2. Com o mínimo default, `userRatingsTotal = 10` ainda ranqueia pela nota; `9` não ranqueia pela nota. Nota nula ou volume nulo não ranqueia pela nota. Desempate: distância.
3. `Mais comentados` continua ordenando por `userRatingsTotal` desc e distância. `Mais próximo` (default) continua ordenando por distância. O mínimo de avaliações não esconde o lugar nessas duas ordens.
4. Dois publicados com o mesmo `PlaceNameNormalizer.matchKey` e distância ≤ `duplicate-radius-meters` (default 50) aparecem uma vez na busca. O sobrevivente é o de maior `userRatingsTotal`; empate de volume, maior nota; empate de nota, menor `id`. Vale para origem Google.
5. O par do QA ("Café da banca" 5,0/2 e "Café da Banca" 4,5/1316, ~5 m) devolve só o de 1.316 avaliações. A regra não cita esses nomes no código de produção.
6. Distância > 50 m ou `matchKey` diferente: os dois continuam na lista. A #95 (nomes PT/EN distintos) fica fora.
7. Hit Google da busca que casa com sobrevivente publicado pelo critério 4 não cria linha nova via `saveIfAbsent`. Hit sem casamento continua gravando como hoje.
8. A linha não sobrevivente **não** é apagada, despublicada nem fundida por esta issue. Some só da resposta da busca.
9. A busca aplica `HardExclusionPolicy`: `PENDING_REVIEW`, `merged_into_id` preenchido, fechado permanente e coordenada inválida não entram.
10. Contrato HTTP da busca permanece: query atual, 200/204/400, raio 5 km, página 20, `rating` e `userRatingsTotal` no JSON com os valores gravados.
11. Mínimo de avaliações e raio de duplicata lêem `voy.places.search.*`. Sem regra por destino e sem lista manual de lugares.
12. Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. Independente de V47 nas irmãs #91/#96.
13. ITs da issue contra Postgres real migrado pelo Flyway. Mockito ou H2 sozinhos não fecham os critérios 1, 4, 5, 7 e 8.
14. `./mvnw clean verify` verde. `ArchitectureFitnessTest` e `OpenApiDocsSmokeTest` verdes.
15. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
16. Nearby, discover, recommendations, LocalScore e o seed de teste da #96 ficam intocados neste Landing.

## Decisões acordadas

Fechadas em 31/12/2026 por execução autônoma pedida pelo Marlon. Criteria 1–16 assumem estes valores. Não há decisão em aberto.

### A. Confiança da nota no ranking

Opções:

1. Esconder da busca todo lugar com menos de N avaliações.
2. Manter o lugar visível; em `Mais avaliados`, a nota só ranqueia com `userRatingsTotal >= N` (default 10). Abaixo disso a nota é ignorada e o desempate é distância.
3. Ordenar `Mais avaliados` por média bayesiana / Wilson, sem corte duro.

**Adotada: 2.** Esconder lugar novo puniria café real com poucas notas. Wilson muda a ordem de todo mundo e exige calibrar prior. O corte 10 é o pedido da issue ("mínimo de avaliações para a nota pesar no ranking"), configurável, e o fixture atual de `High` com 10 avaliações continua válido. 5,0/2 cai para o grupo sem nota ranqueável.

### B. Duplicata genérica versus ação no par do QA

Opções:

1. Apagar, despublicar ou fundir na mão o registro "Café da banca".
2. Colapso só na resposta da busca: mesmo `matchKey`, ≤ 50 m, qualquer origem publicada; sobrevivente = maior volume de avaliações. Sem fusão persistida.
3. Rodar `EntityResolutionService.merge` no request da busca e gravar `merged_into_id`.

**Adotada: 2.** A opção 1 viola a regra de produto (nada manual por lugar) e a #96 já trata seed pontual à parte. A opção 3 mistura escrita de dedup com leitura de busca, corre risco com as irmãs e com a fila de revisão da #67. O colapso na leitura é genérico, reversível e não exige job noturno (#81). 50 m é o raio já usado pelo matcher da #67. Mesmo `matchKey` cobre o par do QA e **não** tenta traduzir nome (#95).

### C. Exibição da nota

Opções:

1. Continuar devolvendo `rating` e `userRatingsTotal` gravados, inclusive 5,0 e 2.
2. Anular `rating` no JSON quando o volume está abaixo do mínimo.
3. Acrescentar campo novo (`ratingConfident` ou nota ajustada).

**Adotada: 1.** O contrato da #54 já expõe os dois campos; o cliente vê 5,0 com 2 avaliações. Anular ou criar campo muda o app. A correção pedida é ranking e duplicata, não o shape.

### D. Onde aplicar exclusão e colapso

Opções:

1. Só na busca (`POST /v1/places/search`), caminho da reprodução.
2. Também em nearby, discover e recommendations.
3. Só persistir a fusão no job de dedup, sem mudar a busca.

**Adotada: 1.** Nearby/discover são o Landing da #80/#82/#95, em paralelo. A busca hoje nem chama `HardExclusionPolicy`; fechamos esse buraco só nela. Discover continua para a #95.

### E. Persistência do hit Google duplicado

Opções:

1. Continuar `saveIfAbsent` por `googlePlaceId` e só colapsar na resposta.
2. Antes de `saveIfAbsent`, se o hit casa com sobrevivente publicado (critério B), não inserir segunda linha.
3. Alterar `OwnBasePlaceMatcher` para também casar origem Google em todo o serviço.

**Adotada: 2.** Só colapsar na leitura deixa o banco crescer a cada busca (#92 já reclama de persistência repetida). Mudar o matcher global pisa no fallback do discover e nas irmãs #80/#67. A busca ganha a guarda local; `saveIfAbsent` e o matcher ficam como estão.

### F. Schema

Opções:

1. Nenhuma migration; regra em memória + propriedades.
2. Coluna `rating_confident` / flag `suspicious` via V47.
3. V47 que apaga ou desativa o par do QA.

**Adotada: 1.** Não há dado novo a persistir. V47 fica livre para irmãs que realmente precisam de schema (#96, #91). Flag persistida viraria trabalho por linha ou job extra. A opção 3 é ação manual por registro.

### G. Mínimo default e raio

Opções:

1. Mínimo 5 avaliações, raio 30 m (piso espacial do score de dedup).
2. Mínimo 10 avaliações, raio 50 m (matcher da #67).
3. Mínimo 20 avaliações, raio 100 m.

**Adotada: 2.** 5 ainda deixa 5,0/5 competir com volume alto. 20 esconde nota estável de lugar pequeno. 30 m é mais apertado que o matcher já aceito; 100 m junta filiais distintas com o mesmo nome fantasia. 10 e 50 m reusam números já calibrados no serviço e cobrem o par a 5 m.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Confirmar em produção se "Café da banca" é fantasma; qualquer ação pontual nesse registro.
- Ranking local-first (#80, #82), base própria (#81), duplicata PT/EN no discover (#95), seed de teste (#96).
- Paginação global da busca (#94), token inválido (#86), busca que rechama Google (#92), `varchar(50)` (#91).
- Fusão persistida, UI de admin, app mobile.
- Pull request, merge, comentário em issue.

## Próximo passo

Revisão do plano. Implementação numa sessão seguinte, a partir de `checks.md`. Sem pull request neste passo.
