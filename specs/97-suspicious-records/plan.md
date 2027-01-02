# Registro suspeito na busca: confiança mínima da nota e colapso genérico de duplicata (Issue #97)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #97 (QA 31/12/2026 contra produção no Render, `develop` @6fcf079). Spec de contexto: `specs/67-v2-nearby-local-first/`. Sem comentários na issue. Work Item `ISSUE-97`. Sessão de plano: `docs/obsidian/Sessions/2026-12-31-issue-97-suspicious-records-lean-plan.md`. Sem `.graphify/GRAPH_REPORT.md`.
> Branch: `fix/97-suspicious-records`. Slug: `specs/97-suspicious-records/plan.md`.
> Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Marlon pediu execução autônoma: cada ponto em aberto lista 2–3 opções, a recomendação é adotada e fica em **Decisões acordadas**.
> Lean-checks independente em 31/12/2026 fechou gaps de ranking, colapso, persistência, arquitetura e provas Maven. Lean-checks independente em 01/01/2027 alinhou Flow, Criteria 4, Landing e provas com a paginação da rodada 4: se o perdedor já saiu numa página só de banco, a página seguinte devolve o vencedor Google ainda não mostrado e não repete o perdedor. Correção de 02/01/2027: `shownPlaceIds` também guarda o id interno, para lugar local sem `googlePlaceId` não se repetir e a página seguinte trazer resultados novos. PR #117 já aberto; esta correção não abre outro.

## Problem

Quem sofre: quem busca lugar pelo app. No QA, `POST /v1/places/search` com o termo `cafe` em Gramado (`-29.3746`, `-50.8764`) devolveu, no 20º lugar, **"Café da banca"** com nota **5,0** e **2** avaliações, a **0,005 km** do ponto. O 19º é **"Café da Banca"**, nota 4,5 com **1.316** avaliações, que parece o lugar real. A suspeita de registro fantasma é opinião do QA, ainda não confirmada.

O que falha hoje, de forma genérica (não só neste par):

- `SearchPlacesService.comparatorFor` em `Mais avaliados` ordena só por `Place.rating` decrescente. Uma nota 5,0 com 2 avaliações ganha de 4,5 com 1.316.
- A ordenação padrão (`Mais próximo`) não usa a nota, mas um registro quase coincidente com o ponto consultado sobe só por estar perto.
- `findPlacesByNameContaining` chama `findByNameContainingIgnoreCase` sem filtrar `visibility`, `merged_into_id` nem `permanently_closed`. A busca também não chama `HardExclusionPolicy`.
- `SearchPlacesService.persistGooglePlaces` grava com `PlacePersistService.saveIfAbsent`, que só olha `googlePlaceId`. Dois IDs Google distintos com o mesmo nome normalizado a poucos metros viram duas linhas. `OwnBasePlaceMatcher` ignora candidato com `origin = GOOGLE`, então o casamento da base própria não junta dois hits Google.
- `PlaceNameNormalizer.sameName("Café da banca", "Café da Banca")` já é verdadeiro: o par do QA é o mesmo `matchKey` (`cafe da banca`).

Verdade desejada: a busca aplica **regras genéricas**, iguais para qualquer destino e qualquer nome. Nota com poucas avaliações não pesa em `Mais avaliados`, e lugar ranqueável vem antes de lugar sem volume mínimo. Duplicata de mesmo nome normalizado a até 50 m do sobrevivente aparece uma vez, ficando o registro de maior volume de avaliações. Nada exige ação manual por lugar, por destino ou pelo nome "Café da banca". A linha continua no banco; a lista é que deixa de repetir o par.

## Flow

1. Cliente chama `POST /api/registration/v1/places/search?place&latitude&longitude&nextPageToken` com corpo opcional `{ "types", "ordination" }`. Contrato de query da #54 permanece. Token de API, quando `REQUIRE_API_TOKEN=true`, continua no filtro.
2. `PlaceController` valida `place`, `latitude` e `longitude` como hoje (ausência → **400**) e chama `SearchPlacesUseCase`.
3. `SearchPlacesService` lê o banco por trecho de nome, aplica tipos e o raio duro de 5 km, depois:
   - descarta o que `HardExclusionPolicy` já exclui nas outras listas (`PENDING_REVIEW`, `merged_into_id` preenchido, fechado permanente, coordenada inválida). A exclusão corre **antes** de `normalizePlace`, porque esse recorte descarta `visibility`, `mergedIntoId` e `permanentlyClosed`;
   - colapsa o conjunto elegível do banco com `SearchDuplicateCollapser` (decisão B);
   - ordena com a confiança da decisão A: em `Mais avaliados`, lugar com nota ranqueável vem **antes** de lugar sem nota ranqueável; entre ranqueáveis, nota desc e distância; entre não ranqueáveis, só distância.
4. Se os sobreviventes do banco ainda não mostrados enchem a página, a busca emite essa página só de banco e **não** chama o Google. Página incompleta dispara `GooglePlacesPort.textSearch` como hoje. Hit Google cujo `googlePlaceId` pertence a linha local excluída sai antes do combinado. Antes do colapso por nome e raio, banco e Google se unem pelo mesmo `googlePlaceId` e fica a linha persistida, com id, fotos e campos locais. O conjunto combinado é colapsado **uma vez** antes de preencher vagas. A busca chama o Google uma vez por request. Se ainda há sobrevivente combinado não mostrado, o token guarda a página Google atual, para o vencedor cujo nome não contém a query voltar no request seguinte. Se os leftovers acabaram, o token HMAC aponta para o `nextPageToken` do Google, e a página Google seguinte é buscada no request seguinte do cliente. Persistência, **depois** do colapso:
   - hit cujo `googlePlaceId` já existe (`findExistingGooglePlaceIds` ou linha já casada pelo nome): `saveIfAbsent` segue o no-op atual;
   - hit que casa com grupo publicado e **não** é o sobrevivente: **não** chama `saveIfAbsent`;
   - hit que casa e **é** o sobrevivente (volume maior que a linha publicada), ou hit sem casamento: chama `saveIfAbsent` como hoje.
   Ao emitir um sobrevivente, todo `googlePlaceId` e todo id interno do grupo colapsado entra em `shownPlaceIds`. O id interno vai no token com o prefixo `local-`, sem `:`, porque o token HMAC separa campos por `:`. A página seguinte pula um candidato quando o **próprio** `googlePlaceId` ou o **próprio** id interno desse candidato já está em `shownPlaceIds`. Lugar local sem `googlePlaceId` não se repete e não ocupa a página seguinte. Se o perdedor já saiu numa página só de banco, a página seguinte ainda devolve o vencedor Google que não foi mostrado e não repete o perdedor.
5. A página é reordenada com o mesmo comparador e o `nextPageToken` HMAC segue o formato atual (`shownPlaceIds` + token Google). Este plano **não** corrige a ordem global entre páginas (#94) nem o token inválido aceito como primeira página (#86).
6. Respostas: itens → **200** `NearbyPlacesResponse`; zero itens na 1ª página → **204**; página seguinte vazia → **200** `{ places: [], nextPageToken: null }`; parâmetro inválido → **400**. Sem status novo. Sem chave i18n nova.

## Impact

**Muda**

- `Mais avaliados` só usa a nota quando `userRatingsTotal` ≥ mínimo configurável (default 10). Lugar ranqueável vem antes de lugar não ranqueável. Abaixo do mínimo a nota não ranqueia; o desempate é distância.
- A busca deixa de devolver dois publicados com o mesmo nome normalizado a ≤ 50 m **do sobrevivente**; fica o de maior `userRatingsTotal`, depois maior nota, depois menor `id`.
- Hit Google da busca que casa com o grupo e perde para o sobrevivente publicado não cria linha nova. Hit que vence o grupo grava como hoje.
- A busca passa a aplicar `HardExclusionPolicy`, alinhada a nearby/discover/recommendations.
- `rating` e `userRatingsTotal` continuam no JSON como estão gravados (decisão C).
- Mínimo e raio entram por `@Value` no `domain`, no mesmo padrão de `LocalScoreCalculator` e `EntityResolutionService`. Sem `@ConfigurationProperties` em `infrastructure.config` (o domínio não pode importar essa camada).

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
| #98 fotos ausentes | Recommendations/discover sem foto principal. A #97 não busca, grava nem omite foto. |
| Demais (#83–#85, #87–#90, #93, #99) | Login, recomendações, validação. Sem overlap de Landing. |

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
| `PlacePersistService.saveIfAbsent` | **Reuso** — insert quando o hit não perde para sobrevivente publicado; a busca consulta o colapso **antes** de gravar |
| `PlaceRepository.findPlacesByNameContaining` | **Reuso** da query; o filtro de visibilidade fica no serviço via `HardExclusionPolicy`, sem mudar a assinatura |
| `PlaceRepository.findExistingGooglePlaceIds` | **Criar** lookup só de ids já gravados, para `saveIfAbsent` no-op sem carregar foto |
| `PlaceResponse` / `NearbyPlacesResponse` | **Reuso** — `rating` e `userRatingsTotal` intactos |
| `SearchDuplicateCollapser` | **Criar** em `domain.service` — agrupa por `matchKey`; entra no grupo só quem está a ≤ raio **do sobrevivente**; escolhe o sobrevivente |
| `SearchRatingConfidence` (ou métodos no collapser/serviço) | **Criar** regra única: nota ranqueável sse `userRatingsTotal >= min` |
| Config `voy.places.search.*` | **Reuso do padrão** `@Value` no `domain`. Sem classe `*Properties` em `infrastructure.config` |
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

Nenhum campo novo. Nenhuma chave i18n nova. OpenAPI de `SearchPlacesRequest.ordination` passa a dizer que `Mais avaliados` ignora nota abaixo do mínimo de avaliações; o path e os status não mudam.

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

Só o que a implementação cria ou edita.

**domain**

- `service/SearchPlacesService.java` — exclusão dura antes de `normalizePlace`, colapso do banco e, na página curta, colapso combinado banco+Google antes de preencher vagas, comparador de `Mais avaliados` com ranqueável antes de não ranqueável, persistência Google só quando o hit não perde para sobrevivente publicado, `@Value` para mínimo e raio, `shownPlaceIds` com todos os `googlePlaceId` e ids internos do grupo emitido, página seguinte que bloqueia só o identificador já mostrado e ainda devolve o vencedor não mostrado
- `service/SearchDuplicateCollapser.java` — **criar**; entra qualquer origem publicada; ordena candidatos por volume desc, nota desc, `id` asc (`id` nulo por último); o primeiro ainda livre vira sobrevivente e absorve só quem tem o mesmo `matchKey` e distância ≤ raio **desse** sobrevivente (sem encadear A–B–C além do raio); o grupo registra `googlePlaceId` e `local-{id}`
- `service/SearchRatingConfidence.java` — **criar**; `eligible(place, minRatings)` verdadeiro só com `userRatingsTotal != null && userRatingsTotal >= minRatings` e `rating != null`
- `PlaceRepository.java` — `findExistingGooglePlaceIds`
- `service/HardExclusionPolicy.java` — **reuso**, sem mudar as regras da #67

**application**

- `controller/request/SearchPlacesRequest.java` — descrição OpenAPI de `ordination`
- Sem DTO novo. Sem advice novo. `PlaceController` só se o texto do `@Operation` da busca precisar repetir a regra.

**infrastructure**

- `resources/application.yaml` — defaults `voy.places.search.min-ratings-for-rank` e `duplicate-radius-meters`
- `PlaceJpaRepository.java` — query só de `googlePlaceId` para `findExistingGooglePlaceIds`
- `RelationalPlaceRepository.java` — existência sem foto para `findExistingGooglePlaceIds`
- Sem `SearchPlacesProperties` / `SearchRatingProperties`
- Flyway: nenhum arquivo

**docs** (na implementação, não neste plano)

- `docs/changes/2026-12-31-search-suspicious-records.md` — regra de confiança, colapso e o que não muda no contrato

**testes** (Postgres real + Flyway via `PostgresItSupport` / `NearbyV2PostgresSupport` e `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham a issue)

- `SearchRatingConfidenceTest` — 9 avaliações inelegível; 10 elegível; nulo inelegível; nota nula inelegível
- `SearchDuplicateCollapserTest` — "Café da banca" e "Café da Banca" a 5 m viram um; 51 m permanecem dois; nomes diferentes a 5 m permanecem dois; sobrevivente é o de 1.316 avaliações; empate de volume fica o menor `id`; origem GOOGLE entra no grupo; A–B 40 m e B–C 40 m com A–C 80 m **não** funde A com C
- `SearchPlacesServiceTest` — `Mais avaliados` com 5,0/2 atrás de 4,5/1316 mesmo quando o 5,0/2 está mais perto; dois não ranqueáveis ordenam por distância; `Mais comentados` e `Mais próximo` inalterados na ordem relativa dos sobreviventes; `PENDING_REVIEW` / `merged_into_id` / fechado somem; hit Google que perde para sobrevivente publicado não chama `saveIfAbsent`; hit Google que vence o grupo chama `saveIfAbsent`; página 2 depois de página só de banco; leftover do banco que perde o par; fantasma já emitido na página só de banco e vencedor Google na página seguinte; leftovers da página Google; lugar local sem `googlePlaceId` não se repete na página seguinte
- `SearchPlacesServiceTest.mustOrderByMostRated` — o fixture atual (`High` 4,9 com 10 avaliações) continua High > Mid > Low com mínimo 10
- `SearchSuspiciousRecordsHttpPostgresTest` — Surefire + `NearbyV2PostgresSupport` / `IT_DATASOURCE_*` (sufixo `*Test`, **não** Failsafe `*IT`): HTTP + Postgres migrado até V46; par do QA some para um item (o de 1.316); `Mais avaliados` não põe 5,0/2 na frente de 4,5/1316; linha duplicada **permanece** no banco; hit Google perdedor não insere segunda linha; hit Google vencedor insere; raio 5 km; página 20; JSON conserva `rating` e `userRatingsTotal` gravados; as mesmas provas de página 2 da unidade, inclusive o fantasma no top 20 do banco e lugares locais sem Google id em mais de uma página, sem repetição e com outros resultados aparecendo
- `SearchSuspiciousRecordsPropertiesHttpPostgresTest.java` — mínimo e raio lidos de `voy.places.search.*` contra Postgres migrado
- `MapPlaceRepository.java` — implementa `findExistingGooglePlaceIds`
- `SearchPlacesRadiusIntegrationTest` — raio 5 km no teste H2 já existente (não fecha sozinho o critério 10)
- `PlaceSearchControllerTest` — 200/204/400
- `OpenApiDocsSmokeTest` — path `/v1/places/search` segue documentado; schema de `ordination` cita o mínimo de avaliações
- `ArchitectureFitnessTest` verde (`domain` sem import de `infrastructure`)
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`
- Gate 2 Places: `PlacesApiClientIT` / smoke live quando `PLACES_API_KEY` real existir; H2/Mockito sozinhos não fecham busca

**fora do Landing**

- Qualquer arquivo de LocalScore, discover, nearby V2, recommendations, jobs, ingestão OSM/FSQ/Cadastur
- `V21`/`V22` e qualquer delete/disable de `ChIJSpaceAdvCanelaTest01` (#96)
- `PlacePersistService` / `OwnBasePlaceMatcher` / `EntityResolutionService` (não mudar o matcher global nem fundir no banco)
- Classe `@ConfigurationProperties` em `infrastructure.config` para esta regra
- `PaginationTokenEncoder` (#86, #94)
- Edição de V1–V46; criação de V47 nesta issue
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Nome de lugar, `googlePlaceId` ou coordenada de Gramado no código de produção

## Criteria

1. Com `ordination = Mais avaliados`, um lugar com `userRatingsTotal` abaixo de `voy.places.search.min-ratings-for-rank` (default 10) não fica à frente de um lugar com volume no mínimo, mesmo que a nota crua seja maior **ou** que o lugar de pouco volume esteja mais perto. Caso do QA: 4,5/1316 vem antes de 5,0/2.
2. Com o mínimo default, `userRatingsTotal = 10` ainda ranqueia pela nota; `9` não ranqueia pela nota. Nota nula ou volume nulo não ranqueia pela nota. Entre não ranqueáveis, e no empate de nota ranqueável, o desempate é distância.
3. `Mais comentados` continua ordenando por `userRatingsTotal` desc e distância. `Mais próximo` (default) continua ordenando por distância. O mínimo de avaliações não esconde o lugar nessas duas ordens.
4. O mesmo `googlePlaceId` aparece uma vez, mesmo com nome diferente ou coordenada além do raio, e a resposta fica com a linha persistida. Dois publicados com o mesmo `PlaceNameNormalizer.matchKey` e distância ≤ `duplicate-radius-meters` (default 50) **do sobrevivente** aparecem uma vez na busca. O sobrevivente é o de maior `userRatingsTotal`; empate de volume, maior nota; empate de nota, menor `id` (`id` nulo perde para `id` preenchido). Vale para origem Google. Encadeamento A–B e B–C dentro do raio não junta A com C se A–C passa do raio. Todo `googlePlaceId` e todo id interno do grupo entra em `shownPlaceIds` quando o sobrevivente é emitido. A página seguinte bloqueia o candidato cujo próprio `googlePlaceId` ou próprio id interno já foi mostrado. Lugar local sem `googlePlaceId` não se repete entre páginas, e a página seguinte traz resultados novos. Se o perdedor já saiu numa página só de banco, a página seguinte devolve o vencedor Google ainda não mostrado e não repete o perdedor.
5. O par do QA ("Café da banca" 5,0/2 e "Café da Banca" 4,5/1316, ~5 m) devolve só o de 1.316 avaliações. A regra não cita esses nomes no código de produção.
6. Distância > 50 m do sobrevivente ou `matchKey` diferente: os dois continuam na lista, salvo quando os dois têm o mesmo `googlePlaceId`. A #95 (nomes PT/EN distintos) fica fora.
7. Hit Google da busca que casa pelo critério 4 e **perde** para o sobrevivente publicado não cria linha nova via `saveIfAbsent`. Hit que **vence** o grupo, ou hit sem casamento, continua gravando como hoje.
8. A linha não sobrevivente **não** é apagada, despublicada nem fundida por esta issue. Some só da resposta da busca.
9. A busca aplica `HardExclusionPolicy` antes de `normalizePlace`: `PENDING_REVIEW`, `merged_into_id` preenchido, fechado permanente e coordenada inválida não entram. Hit Google com o mesmo `googlePlaceId` de uma linha local excluída também não entra.
10. Contrato HTTP da busca permanece: query atual, 200/204/400, raio 5 km, página 20, `rating` e `userRatingsTotal` no JSON com os valores gravados. OpenAPI de `ordination` cita o mínimo de avaliações em `Mais avaliados`.
11. Mínimo de avaliações e raio de duplicata lêem `voy.places.search.*` via `@Value` no `domain`. Sem regra por destino e sem lista manual de lugares. Sem `@ConfigurationProperties` em `infrastructure.config`.
12. Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. Independente de V47 nas irmãs #91/#96.
13. ITs da issue contra Postgres real migrado pelo Flyway, classe `*HttpPostgresTest` no Surefire com `IT_DATASOURCE_*`. Failsafe só pega `*IT`. Mockito ou H2 sozinhos não fecham os critérios 1, 4, 5, 7, 8 e 10.
14. `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e `OpenApiDocsSmokeTest` verdes. Mudança no caminho de busca exige o Gate 2 live de Places no DoD quando houver `PLACES_API_KEY` real.
15. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
16. Nearby, discover, recommendations, LocalScore, o seed de teste da #96 e as fotos da #98 ficam intocados neste Landing.

## Decisões acordadas

Fechadas em 31/12/2026 por execução autônoma pedida pelo Marlon. Criteria 1–16 assumem estes valores. Não há decisão em aberto.

### A. Confiança da nota no ranking

Opções:

1. Esconder da busca todo lugar com menos de N avaliações.
2. Manter o lugar visível; em `Mais avaliados`, a nota só ranqueia com `userRatingsTotal >= N` (default 10). Lugar ranqueável vem antes de não ranqueável. Abaixo disso a nota é ignorada e o desempate é distância.
3. Ordenar `Mais avaliados` por média bayesiana / Wilson, sem corte duro.

**Adotada: 2.** Esconder lugar novo puniria café real com poucas notas. Wilson muda a ordem de todo mundo e exige calibrar prior. O corte 10 é o pedido da issue ("mínimo de avaliações para a nota pesar no ranking"), configurável, e o fixture atual de `High` com 10 avaliações continua válido. 5,0/2 cai para o grupo sem nota ranqueável e fica atrás de qualquer lugar ranqueável, mesmo estando mais perto.

### B. Duplicata genérica versus ação no par do QA

Opções:

1. Apagar, despublicar ou fundir na mão o registro "Café da banca".
2. Colapso só na resposta da busca: mesmo `matchKey`, ≤ 50 m do sobrevivente, qualquer origem publicada; sobrevivente = maior volume de avaliações. Sem fusão persistida. Sem encadear além do raio.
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
2. Depois do colapso, se o hit casa com o grupo publicado e **não** é o sobrevivente, não inserir segunda linha. Se o hit vence o grupo, gravar.
3. Alterar `OwnBasePlaceMatcher` para também casar origem Google em todo o serviço.

**Adotada: 2.** Só colapsar na leitura deixa o banco crescer a cada busca (#92 já reclama de persistência repetida). Recusar insert sempre que existir qualquer linha publicada no mesmo nome/raio impediria gravar o lugar real quando só o fantasma já está no banco. Mudar o matcher global pisa no fallback do discover e nas irmãs #80/#67. A busca ganha a guarda local; `saveIfAbsent` e o matcher ficam como estão.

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

- Confirmar em produção se "Café da banca" é fantasma; qualquer ação pontual nesse registro.
- Ranking local-first (#80, #82), base própria (#81), duplicata PT/EN no discover (#95), seed de teste (#96), fotos ausentes (#98).
- Paginação global da busca (#94), token inválido (#86), busca que rechama Google (#92), `varchar(50)` (#91).
- Fusão persistida, UI de admin, app mobile.
- Pull request, merge, comentário em issue.

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem pull request neste passo.
