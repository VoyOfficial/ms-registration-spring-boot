# Recomendações vazias em São Paulo: 404 esperado, caminho vazio lento (Issue #90)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #90 (QA 31/12/2026, produção Render, `develop` @ `6fcf079`) + spec `specs/67-v2-nearby-local-first/` + contrato de `GET /v1/places/recommendations`.
> Branch: `fix/90-sp-recommendations`. Slug: `specs/90-sp-recommendations/plan.md`.
> Feedforward: Work Item `ISSUE-90` não existe. Sessão da Issue não existe. Parent: nenhum. Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo (#80–#99). #85, #86, #87 e #93 também tocam `GetRecommendedPlacesService`. Este plano **não** implementa essas issues. Overlap principal: #93 (expansão além do `range`).

## Diagnóstico

O **404 é o contrato**, não um bug de inventário. O caminho vazio **é** o problema real: 1–2,6 s para dizer que não há recomendação.

Evidência:

1. Contrato atual (`PlaceController`, OpenAPI, `RecommendedPlacesNotFoundException`, `messages.properties`): lista vazia na primeira página → **404** `error.places.recommendation.not.found` (`não encontrado`). Página seguinte com token e lista vazia → **200** vazio. Discover usa 204; recomendações não.
2. Spec #67: `/recommendations` continua **só patrocinados** com `voy.places.recommendations.seed.enabled=false` (default). Orgânicos ficam em `/discover`. Seed V2.1 desligado não completa a lista.
3. Flyway V21/V22 semeia **11** patrocinados em Gramado/Canela. São Paulo (`-23.5614, -46.6559`) fica a ~850 km. A expansão para no teto `limitMaxBoundingBox=50` km, então Gramado nunca entra na caixa de SP.
4. Reprodução local em Postgres 16 + Flyway até **V46**, jar de `6fcf079`:
   - Gramado: **200** com os 11 seeds (~8–25 ms).
   - SP só com seed: **404** `não encontrado` (~16–23 ms). Sem orgânicos na caixa, 9 consultas vazias ainda são baratas neste host.
   - SP + 50 lugares orgânicos (`status=false`, sem janela) e foto de 80 KB: **404** em ~128–155 ms.
   - SP + 150 orgânicos e ~16 MB de fotos: **404** em ~328–431 ms.
   - `EXPLAIN ANALYZE` da caixa de 50 km: Seq Scan, 150 linhas, **0,085 ms**. O SQL da caixa não explica 1–2,6 s.
5. Produção (logs Render, 31/12/2026 ~11:41 UTC): sete `GET .../recommendations?latitude=-23.5614&longitude=-46.6559` seguidos; intervalos 1,5–3,1 s, alinhados ao 1–2,6 s da issue. Às 11:41:24 o nearby 10 km em SP já achava **17** lugares; depois do cache Google da própria QA, 37–52. Esses lugares **não** são patrocínio ativo (`status`, `start_recommendation`, `end_recommendation`).
6. Causa da latência em `GetRecommendedPlacesService.findActiveRecommendedPlaces` (loop ~136–163) + `RelationalPlaceRepository.findPlacesWithinBoundingBox`:
   - Raio inicial 10 km, passo 5 km, teto 50 km → raios **10, 15, 20, 25, 30, 35, 40, 45, 50** (9 consultas) enquanto a lista filtrada tiver menos que `offset + pageSize + 1` (default 6).
   - Cada consulta chama `findByBoundingBox`, que devolve **todo** lugar publicado na caixa, inclusive orgânico sem patrocínio.
   - Cada consulta hidrata foto principal (`toListWithPrincipalPhoto` → `place_photos.image_base64`).
   - O Java descarta não patrocinado / fora da janela / exclusão dura e, se a lista continuar vazia, expande de novo.
   - No Render free, 9 idas ao Postgres remoto carregando blobs de foto dos orgânicos de SP batem 1–2,6 s. O 404 em si está correto.

Não semear patrocínio em São Paulo nesta issue. Inventário comercial fica fora.

## Problem

Quem sofre: o app e qualquer cliente que abre recomendações fora de Gramado/Canela, hoje São Paulo. `GET /api/registration/v1/places/recommendations?latitude=-23.5614&longitude=-46.6559` devolve 404 `não encontrado` depois de 1–2,6 s.

Verdade desejada: sem patrocinado ativo no teto de expansão vigente, a mesma chamada continua **404** com a mesma chave i18n, e o caminho vazio deixa de expandir 9 vezes e de carregar foto de lugar orgânico. Com patrocinados em Gramado, a lista 200 permanece. A expansão para preencher página incompleta continua existindo; o teto em relação ao `range` pedido fica com a #93.

## Flow

1. Cliente → `GET /api/registration/v1/places/recommendations?latitude&longitude&range&pageSize&nextPageToken` → `PlaceController` → `GetRecommendedPlacesUseCase` → `GetRecommendedPlacesService`.
2. Validação atual permanece: `pageSize` acima do máximo e `range` acima de 50 km → 400. Faixa de coordenada (#85), `pageSize`/`range` não positivos (#87) e token inválido (#86) **não** mudam neste plano.
3. `findActiveRecommendedPlaces` passa a ler só candidatos de recomendação **sem foto**, pela porta nova `PlaceRepository.findActiveRecommendedPlacesWithinBoundingBox`. A consulta já exige `status = true`, `end_recommendation` não nulo e janela aberta na data corrente, além dos filtros de visibilidade/fusão/fechado que a caixa já aplica. `HardExclusionPolicy` e haversine no raio corrente continuam no serviço.
4. Caminho vazio: uma leitura no **teto de expansão que o loop atual alcançaria** (hoje `LIMIT_MAX_BOUNDING_BOX` = 50 km quando o default é 10 km e o passo é 5 km; se a #93 já tiver limitado o loop ao `range` pedido, o teto é esse). Zero candidato ativo nesse teto → `RecommendedPlacesNotFoundException` → **404**. Sem as 9 expansões. Sem foto.
5. Caminho com resultado: o loop de expansão atual permanece (preencher até `minimumPlaces`), agora sobre a consulta sem foto. Ordenação ranking (nulos por último) e distância. Paginação por offset. Foto principal só dos ids da **página** devolvida, reusando `findPlacesByIds` (já hidrata foto). `isSaved` como hoje.
6. Seed V2.1: se a flag estiver ligada, `finish` / `RecommendationSeedPolicy` seguem iguais. Lista final vazia ainda vira 404. Flag desligada: orgânico de SP continua fora da resposta.
7. Primeira página vazia no controller continua 404. Token de página além do total continua 200 vazio.

## Impact

**Muda**

- Caminho vazio de `/recommendations` (SP e qualquer ponto sem patrocinado ativo no teto) responde 404 sem varrer 9 caixas nem hidratar foto de orgânico.
- A leitura de recomendações deixa de usar `findPlacesWithinBoundingBox` (caixa genérica + foto de todos). Nearby/discover/search não mudam de porta.
- Testes HTTP novos contra Postgres migrado (Flyway até V46; V47 só se outra irmã já tiver entrado em `develop` e esta branch precisar de índice — ver decisão D).

**Não muda**

- 404 + `não encontrado` quando não há recomendação; 200 com lista quando há; 200 vazio em página além do total.
- Só patrocinados com seed desligado; seed V2.1 e `recommendationType`.
- Defaults 10 km / passo 5 km / teto 50 km / página 5. Semântica do `range` versus expansão: **#93**.
- Validação de coordenada (#85), token (#86), `pageSize`/`range` (#87).
- Seeds V21/V22, registro `POST /v1/places`, nearby, discover, search, fotos faltando (#98), registro de teste Canela (#96).
- App mobile. Nenhuma migration V1–V46 editada.

**Coordenação**

- #93 também edita o loop 136–163. Esta branch **não** impede expansão além do `range` e **não** adiciona filtro haversine extra além do que o serviço já faz no raio corrente. O probe vazio usa o mesmo teto que o loop usa **depois** do que já estiver em `develop`. Quem integrar por último rebaseia `GetRecommendedPlacesService` e preserva os dois comportamentos: 404 rápido no vazio (#90) e respeito ao `range` (#93).
- #85/#86/#87: não tocar validação nem `decodeOffset`.
- #98: hidratar foto da página não baixa foto nova do Google; só lê o que já está no banco.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `GetRecommendedPlacesService` / `GetRecommendedPlacesUseCase` | **Editar** — probe vazio no teto; loop sem foto; hidratar foto só da página |
| `PlaceRepository` | **Editar** — default `findActiveRecommendedPlacesWithinBoundingBox` para doubles de teste; `findPlacesByIds` reusado para foto da página |
| `PlaceJpaRepository` | **Editar** — query JPQL/nativa de recomendação ativa na caixa, sem coleção de fotos |
| `RelationalPlaceRepository` | **Editar** — implementar a porta nova com `toListWithoutPhotos`; **não** mudar `findPlacesWithinBoundingBox` (nearby/outros) |
| `HardExclusionPolicy`, `GeoCalculator`, `PaginationTokenEncoder` | **Reuso** |
| `RecommendationSeedPolicy` | **Reuso** — flag default false |
| `RecommendedPlacesNotFoundException` / `ExceptionHandlerAdvice` / i18n | **Reuso** |
| `MapPlaceRepository` e mocks de `GetRecommendedPlacesServiceTest` | **Editar** — stub da porta nova |
| `Place` / `PlaceModel` / `registration.place` | **Reuso** — sem coluna nova |
| Flyway | **Sem migration** nesta entrega (decisão D). V1–V46 intactas |
| Índice novo, seed SP, Redis, cache HTTP | **Não criar** |

Busca de reuso: já existem `findPlacesWithinBoundingBox`, `findByLocalScoreGreaterThanNear`, `toListWithoutPhotos` e `findPlacesByIds`. Não criar serviço, use case ou controller novos.

## Surface

Contexto: `/api/registration`. Contrato externo **igual**.

**`GET /v1/places/recommendations`**

| Status | Quando |
| --- | --- |
| 200 | Há ao menos um patrocinado ativo no conjunto que o loop atual monta. Corpo `NearbyPlacesResponse`. |
| 200 | `nextPageToken` presente e a fatia pedida está vazia. |
| 404 | Primeira página sem recomendação. `DefaultResponse`, `error.places.recommendation.not.found` → `não encontrado`. |
| 400 | `latitude`/`longitude` ausentes ou não numéricos; `range` acima de 50 km; `pageSize` acima do máximo. Demais 400 das irmãs ficam fora. |

Sem chave i18n nova. Sem campo novo. OpenAPI já declara 404; `OpenApiDocsSmokeTest` permanece.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `repository/PlaceRepository.java` — `findActiveRecommendedPlacesWithinBoundingBox(BoundingBox, LocalDate)` default vazio ou delegando à caixa atual, para doubles
- `service/GetRecommendedPlacesService.java` — probe no teto; loop na porta nova; `findPlacesByIds` na página

**infrastructure**

- `jpa/PlaceJpaRepository.java` — query de recomendação ativa na caixa (`status = true`, `end_recommendation` não nulo, janela, visibilidade publicada, não fundido, não fechado)
- `relational/RelationalPlaceRepository.java` — porta nova sem foto

**test support**

- `src/test/java/br/voy/testsupport/MapPlaceRepository.java` — implementar a porta nova

**testes** (Postgres real + Flyway via `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`. H2 de `RecommendedPlacesIntegrationTest`, repositório em memória e Mockito sozinhos **não** fecham os critérios)

- `GetRecommendedPlacesServiceTest` — vazio: uma leitura no teto, sem expansão 10→50; com 1 patrocinado e mínimo 6, ainda expande; Gramado-like continua lista; seed desligado não inclui orgânico
- `RecommendedPlacesEmptyPathHttpPostgresTest` (nome fecha na implementação) — schema Flyway real: SP `-23.5614,-46.6559` → 404 e corpo `não encontrado`; Gramado `-29.3746,-50.8764` → 200 com seed V21; SP com ≥50 orgânicos publicados com foto em `place_photos` continua 404; a porta nova não devolve esses orgânicos; página Gramado continua trazendo foto quando a linha tem `place_photos`
- `RecommendedPlacesIntegrationTest` / `GetRecommendedPlacesServiceTest` / `SponsoredOnlyRecommendationTest` / `NearbyV2SeedHttpPostgresTest` / `PlaceControllerTest` 404 / `OpenApiDocsSmokeTest` / `ArchitectureFitnessTest` continuam verdes
- `./mvnw clean verify` verde

**docs**

- `docs/changes/2026-12-31-recommendations-empty-path.md` — latência do 404 vazio (`.cursor/rules/documentation.mdc`)

**fora do Landing**

- `PlaceController` além do necessário (contrato 404 já existe)
- Validação #85/#86/#87, teto de `range` #93, fotos faltando #98, seed Canela #96
- Edição de V1–V46; V47 só na condição da decisão D
- Comentário ou javadoc de comportamento; arquivo > 1000 linhas

**sobreposição de arquivo:** `GetRecommendedPlacesService.java`, `GetRecommendedPlacesServiceTest.java`, `PlaceJpaRepository.java`, `RelationalPlaceRepository.java`, `PlaceRepository.java`. Diff mínimo. Não reformatar o serviço inteiro.

## Criteria

1. `GET /v1/places/recommendations?latitude=-23.5614&longitude=-46.6559` sem patrocinado ativo no teto de expansão responde **404** com `não encontrado` (`error.places.recommendation.not.found`). Isso é o contrato; a issue não troca 404 por 200 vazio.
2. A mesma chamada em Gramado (`-29.3746,-50.8764`) continua **200** com patrocinados do seed V21/V22, ordenados por ranking e distância.
3. Lugar orgânico em SP (`status=false` ou sem `end_recommendation`) **não** entra na resposta, com seed desligado.
4. Caminho vazio faz **uma** leitura de candidatos no teto de expansão vigente e **não** percorre os raios 10→50 km. Com seed-only local, o 404 de SP não depende de 9 hidratações de foto.
5. A leitura de candidatos de recomendação **não** carrega `place_photos`. Foto principal entra só nos itens da página 200, via `findPlacesByIds` ou equivalente já existente.
6. Com pelo menos um patrocinado ativo e contagem abaixo de `minimumPlaces`, o loop de expansão **continua** (comportamento atual de preencher página). O teto versus `range` pedido permanece o de `develop` até a #93.
7. Seed V2.1 desligado: nenhum `VOY_RECOMMENDED`. Seed ligado: política atual intacta; lista final vazia ainda 404.
8. Primeira página vazia → 404; `nextPageToken` além do total → 200 com `places` vazio. Token inválido continua o comportamento atual (#86 fora).
9. ITs desta issue sobem Postgres com Flyway real (`NearbyV2PostgresSupport` ou `PostgresItSupport`). H2, memória e Mockito não são a única prova.
10. `./mvnw clean verify` verde. `ArchitectureFitnessTest` e `OpenApiDocsSmokeTest` verdes. OpenAPI de `/recommendations` segue com 404.
11. Nenhuma migration V1–V46 editada. Sem V47 nesta entrega, salvo a condição da decisão D. Sem seed novo de São Paulo.
12. #85, #86, #87 e #93 não são implementadas aqui. Diff de `GetRecommendedPlacesService` fica no probe vazio, na porta sem foto e na hidratação da página.
13. Código de produção novo ou editado sem comentário nem javadoc de comportamento. Nenhum arquivo do Landing passa de 1000 linhas.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções; a recomendação foi adotada.

### A. 404 versus lista vazia

1. Manter **404** `não encontrado` quando a primeira página não tem recomendação.
2. Trocar para **200** com `places: []`.
3. Trocar para **204**, como o discover.

**Adotado: 1.** O contrato, o OpenAPI, o controller e a própria issue aceitam 404 rápido. 200/204 quebraria o app que já trata 404.

### B. Como acelerar o caminho vazio

1. Uma leitura no teto de expansão; zero candidato ativo → 404. Caminho com resultado mantém o loop atual, sem foto.
2. Só pular expansão quando a primeira caixa (10 km) vier vazia.
3. Sempre consultar o teto e devolver tudo que estiver nele, abandonando a expansão.

**Adotado: 1.** A opção 2 ainda expandiria se SP tiver orgânico na caixa de 10 km (produção tinha 17+). A opção 3 muda quem entra na lista e pisa na #93. A opção 1 corta o 404 lento e deixa o preenchimento de página como está.

### C. Fotos no caminho de recomendações

1. Candidatos sem foto; hidratar só a página 200.
2. Continuar hidratando foto em cada expansão e só cortar o número de voltas.
3. Nunca devolver foto em recomendações.

**Adotado: 1.** A opção 2 ainda pagaria blob de orgânico em cada volta enquanto o loop existir. A opção 3 piora a #98. Nearby continua com `findPlacesWithinBoundingBox`.

### D. Migration

1. Nenhuma migration; filtro na query + índice V30 já existente (`visibility, latitude, longitude`).
2. `V47__place_active_recommendation_idx.sql` com índice parcial de patrocínio ativo.
3. `V47` semeando patrocínio em São Paulo.

**Adotado: 1.** `EXPLAIN` local da caixa é sub-milissegundo; o custo é foto × 9 voltas. Sem índice novo e sem inventário comercial. Se, na implementação, o `EXPLAIN` no schema Flyway com volume de produção mostrar Seq Scan dominante **e** nenhuma irmã tiver criado V47, reabrir só este item; até lá V47 não entra. Se outra irmã já tiver V47 em `develop`, esta branch não edita essa migration.

### E. Teto do probe versus #93

1. Probe usa o mesmo teto que o loop de expansão usa no código vigente desta branch/`develop`. Não alterar a relação `range` × expansão.
2. Probe usa só o `range` pedido (default 10 km), mesmo que o loop ainda vá a 50 km.
3. Esperar a #93 entrar em `develop` antes de qualquer mudança da #90.

**Adotado: 1.** A opção 2 faria o 404 ignorar patrocinado que o loop atual ainda alcançaria entre o `range` e 50 km, misturando as duas issues. A opção 3 atrasa o 404 lento sem necessidade. Integração: rebase em cima da #93 se ela entrar primeiro; o probe acompanha o teto novo.

### F. Como provar latência

1. IT Postgres: 404 em SP com dezenas de orgânicos + fotos; unidade garante uma leitura no vazio; sem SLA de produção no CI.
2. Exigir `< 300 ms` no IT local.
3. Exigir `< 1 s` contra o Render no CI.

**Adotado: 1.** O host de CI não é o Render free. O bug some quando o vazio deixa de fazer 9 leituras com foto. Relógio de produção fica fora do gate.

### G. Seed comercial em São Paulo

1. Não semear patrocínio em SP nesta issue.
2. Semear um conjunto mínimo de SP para o 404 sumir.
3. Ligar o seed V2.1 para preencher com LocalScore.

**Adotado: 1.** O 404 é falta de patrocinado, comportamento pedido pelo contrato #67. Ligar seed ou inventar patrocínio muda produto, não a latência.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`; `/speckit.lean-checks` de código.
- #85, #86, #87, #93 e as demais irmãs #80–#99.
- Abrir PR, merge, comentário em issue.
- Ligar seed V2.1, ingerir OSM, corrigir foto ausente, remover o registro de teste de Canela.

## Próximo passo

Revisão humana do plano. `/speckit.lean-checks` numa janela nova deriva de novo os checks se o plano mudar. Implementação em sessão seguinte. Sem PR nesta etapa.
