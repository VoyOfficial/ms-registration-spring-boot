## Plano de implementação (Spec-Lean + SpecFlow/Gherkin): V2 de lugares próximos — base própria primeiro, Google só como último recurso

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria) com cenários **SpecFlow/Gherkin** por fase, em ordem de implementação.
> Base: issue #67 + comentário de decisões `7654957975` (12/12/2026) + decisões do dono de 21/12/2026 (`7912476936` zonas OSM, `7912608991` Tripadvisor Location ID, `7912609407` arquivos nativos, `7912610275` selo de cobertura, `7912610676` `is_chain`). Branch `plan/67-v2-nearby-places`.
> Slug: `specs/67-v2-nearby-local-first/plan.md`.
> Escopo: **somente V2**. O comportamento V1 de `GET /v1/places` (#66/#68/#70) não é reescrito aqui.

---

## Problem

Hoje `GetNearbyPlacesService` usa a tabela `registration.place` como **cache do Google**: consulta o banco por distância (`PlaceJpaRepository.findNearbyPlacesByCoordinates`, fórmula esférica, sem filtro de destino), e quando a página de 20 não enche chama o Google Nearby Search e persiste tudo, sem TTL, sem proveniência, sem dedup e sem noção de "local". Isso (a) deixa o Google como fonte de descoberta, (b) guarda conteúdo do Google por prazo indeterminado (limite dos termos), (c) não distingue lugar local de armadilha turística e (d) não tem teto de custo por destino.

Verdade desejada na V2 (decisões do comentário `7654957975`):
- A **base própria** (OSM, FSQ OS Places, Cadastur, curadores) é a fonte principal e vive como linhas reais em `place`. Google/Tripadvisor/Foursquare pago só **sob demanda**, e o Google **nunca descobre**: só geocodifica/enriquece lugar conhecido ou entra como último recurso quando a página fica incompleta.
- Cada lugar tem **origem**, **vínculos externos** (`place_source_link`) e o campo `is_local`.
- **Dados first-party (saves, check-ins, avaliações próprias) estão FORA do MVP.** Os sinais `localShare` e `saves` do LocalScore existem na fórmula mas ficam **inativos (0)**.
- Lista de próximos = **distância como filtro duro** (raio padrão 10 km, buffer de 3 km no polígono do destino) + **prioridade por relevância local** (LocalScore); "em observação" no fim; **exclusões duras em todas as listas**.
- Dados do Google têm **TTL de 30 dias**, sem deleção (stale-while-revalidate com script mensal), **sem features derivadas** de dados do Google. O **Tripadvisor Location ID** vive numa tabela de mapeamento `place → tripadvisor_location_id`, preenchida aos poucos a partir de cruzamentos OSM/FSQ; o curador pode corrigir; sem mapeamento o fallback segue sem Tripadvisor.
- Zonas turísticas (`tourist_hotspot`) são **derivadas automaticamente do OSM** (categorias `attraction`/`viewpoint`/`museum`/`theme_park`). Não há lista manual nem seed de hotspots.
- Adapters na borda convertem arquivos nativos OSM/FSQ OS/Cadastur para o JSON simplificado; o restante do pipeline lê só esse contrato.
- O selo de cobertura do destino exige **uma** fonte aberta ingerida com sucesso.
- `is_chain` é preenchido na ingestão (OSM `brand`/`brand:wikidata` ou FSQ OS `chains` não vazio); Cadastur não indica rede; a curadoria nunca grava `is_chain`.
- Orçamento diário do Google em **tabela de config por destino** (Gramado/Canela: 150/dia; pico 2,5×–3× = 375–450/dia).
- `GET /v1/places/recommendations` continua **só patrocinados**; na V2.1 entra seed temporário de lugares com **LocalScore > 0,8** rotulados *Voy!-recommended*.

## Flow

1. **Cliente** → `GET /api/registration/v1/places/discover?latitude&longitude&radius&placeType&nextPageToken` (V2) → `PlaceController` → `DiscoverPlacesUseCase` → `DiscoverPlacesService`.
2. Service resolve o **destino** da coordenada (`DestinationRepository`: polígono + buffer 3 km); raio default 10 km (config global).
3. Lê da base própria (`PlaceRepository`: bounding box + haversine **dentro do raio**), aplica **exclusões duras**, ordena (locais por LocalScore → demais → "em observação" por hotspot/distância) e pagina (token HMAC já existente).
4. Página incompleta ⇒ **último recurso**: `GoogleFallbackService` consome quota do destino (`DestinationQuotaPort`); chama Google primeiro; o Tripadvisor Location ID vem da tabela de mapeamento (ou de um vínculo TRIPADVISOR já existente). Sem mapeamento, o fallback segue **sem** chamar o Tripadvisor. Com mapeamento, Tripadvisor entra só para nota (*score-only*, transitório). Resultado passa pelas exclusões duras, é marcado como `lastResort` (transparente), persistido com `expires_at`. **Falha, timeout ou quota estourada ⇒ devolve só o que o banco tem** (200, sem erro).
5. Respostas: itens ⇒ **200** `NearbyPlacesResponse`; zero itens na 1ª página ⇒ **204**; token inválido ⇒ erro já mapeado em `InvalidPaginationTokenException`; parâmetros inválidos ⇒ **400**; raio acima do limite ⇒ erro já existente de range.
6. **Curador** (autenticado) → `POST /v1/curators/places` ⇒ cria/vincula lugar com prova local ⇒ `is_local=true` ⇒ recalcula LocalScore. Sem login ⇒ **401**; usuário sem papel de curador ⇒ **403**.
7. **Jobs em lote** (fora do request): os 8 jobs (`OpenDataSyncJob`, `CadasturSyncJob`, `EntityResolutionJob`, `DestinationBackfillJob`, `TouristHotspotDerivationJob`, `LocalScoreRecomputeJob`, `CoverageReportJob`, `GoogleRevalidationJob`) disparam por `@Scheduled` atrás de `voy.jobs.enabled` / `VOY_JOBS_ENABLED` (default desligado, ligado só em produção) com crons configuráveis. `TouristHotspotDerivationJob` roda depois da ingestão OSM e antes do `LocalScoreRecomputeJob`.
8. **Curador** corrige um mapeamento Tripadvisor em `PUT /v1/curators/places/{placeId}/tripadvisor-mapping`. Sem login ⇒ **401**; sem papel de curador ⇒ **403**; lugar inexistente ⇒ **404**.
9. **Recomendações**: `GET /v1/places/recommendations` ⇒ patrocinados ativos (ranking, nulos por último, depois distância); com seed V2.1 ligada e poucos patrocinados, completa com LocalScore > 0,8 rotulado *Voy!-recommended*.

## Impact

**Muda**
- Novo endpoint V2 de descoberta com base própria primeiro; exclusões duras passam a valer em **todas** as listas (nearby V1, discover, recommendations).
- `place` ganha proveniência, `is_local`, TTL do Google, LocalScore e visibilidade (fila de revisão).
- Novas tabelas: `place_source_link`, `place_dedup_candidate`, `destination`, `destination_quota`, `destination_peak_period`, `google_call_usage`, `tourist_hotspot`, `place_tripadvisor_mapping`, `curator`, `place_curation`.
- `tourist_hotspot.source` (`OSM_DERIVED` / `MANUAL`); cada execução do job de zonas apaga e recria só as linhas `OSM_DERIVED` do destino.
- Jobs de ingestão, derivação de zonas e de revalidação mensal; endpoints de curador, inclusive correção do mapeamento Tripadvisor.
- `is_chain` passa a ser gravado na ingestão e continua nos sinais `hidden`/`value` do LocalScore.

**Não muda**
- Corpo da issue, board, V1 em produção (`GET /v1/places` mantém paginação/raio padrão de 5 km), cadastro de patrocínio (`POST /v1/places`, `sponsor` V20), busca por nome (`POST /v1/places/search`, #54), app mobile.
- **Nada de first-party** (sem tabela/endpoint de saves/check-ins/avaliações próprias para o LocalScore; `user_saved_places` V17 continua só como recurso do app e **não** alimenta o score).
- Nenhuma linha é apagada por expiração.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `Place` (domain) / `PlaceModel` / `registration.place` | **Editar** (novas colunas; `google_place_id` único continua) |
| `PlaceRepository` / `PlaceJpaRepository` / `RelationalPlaceRepository` | **Editar** (queries por raio com visibilidade/exclusões; upsert por vínculo) |
| `GooglePlacesPort` (`getNearbyPlaces`, `getPlaceDetails`, `getPlaceFromText`, `textSearch`), `PlacesApiClient`, `GooglePlacesAdapter` (+ mock) | **Reuso** (fallback, enriquecimento, geocodificação) |
| `PlacePersistService` (`saveIfAbsent`), `PlaceEnrichmentService` | **Editar** (origem preservada, sem duplicar) |
| `GetNearbyPlacesService` (V1), `NearbyPaginationToken`, `PaginationTokenEncoder`, `GeoCalculator` | **Reuso**; V1 só ganha o filtro de exclusões duras |
| `GetRecommendedPlacesService` | **Editar** (seed V2.1 atrás de flag) |
| `CurrentUserPort` / `CurrentUserHelper`, tabela `user` (V4) | **Reuso** (login do curador) |
| `ApiDocumentationValidator`, `ArchitectureFitnessTest` | **Reuso** como gates |
| Portas novas: `PlaceSourceLinkRepository`, `DedupCandidateRepository`, `DestinationRepository`, `DestinationQuotaPort`, `CuratorRepository`, `OpenDataSourcePort` (OSM/FSQ OS/Cadastur), `TripadvisorPort`, `TripadvisorMappingRepository` | **Criar** (interfaces em `domain`, impl em `infrastructure`) |
| Serviços de domínio: `DiscoverPlacesService`, `LocalScoreCalculator`, `HardExclusionPolicy`, `EntityResolutionService`, `GoogleFallbackService`, `GoogleRevalidationService`, `CurationService`, `RecommendationSeedPolicy`, `TouristHotspotDerivationService`, `TripadvisorMappingService` | **Criar** |
| Adapters de borda: `OsmExtractAdapter`, `FsqOsPlacesAdapter`, `CadasturAdapter` | **Editar** (converter nativo → JSON simplificado + `brand`/`chains`/`tripadvisorLocationId`) |

## Surface

| Método/path (context `/api/registration`) | Mudança |
| --- | --- |
| `GET /v1/places/discover` | **Novo (V2).** Query: `latitude`, `longitude` (obrigatórios), `radius` (m; default **10 000**), `placeType`, `nextPageToken`. Resposta `NearbyPlacesResponse` (reuso) com campos **aditivos** em `PlaceResponse`: `origin`, `isLocal`, `lastResort`, `inObservation`. 200 / 204 / 400 / 422 (token) |
| `GET /v1/places` | Contrato igual (400 + `DefaultResponse`, raio padrão 5 km, paginação V1); passa a aplicar exclusões duras. `voy.places.v2.nearby-enabled` não troca o contrato de token nem o raio padrão |
| `GET /v1/places/recommendations` | Contrato igual (**só patrocinados**); campo aditivo `recommendationType` (`SPONSORED` / `VOY_RECOMMENDED`) |
| `POST /v1/curators/places`, `GET /v1/curators/places` | **Novos.** Exigem login + papel de curador; 201/200, 401, 403, 409 (duplicado), 422 |
| `PUT /v1/curators/places/{placeId}/tripadvisor-mapping` | **Novo.** Curador corrige o Location ID; 200, 401, 403, 404, 422. A curadoria **não** grava `is_chain`. |
| `POST /v1/admin/places/dedup/{id}/resolve` | **Novo** (revisão manual): `MERGE` ou `KEEP_SEPARATE`; 200, 404, 409 |

i18n: novas chaves em `messages*.properties` só para erros novos (curador não autorizado, par já resolvido). Fallback do Google **nunca** vira erro para o cliente.
Propriedades novas (`voy.places.*`): `v2.default-radius-meters=10000`, `v2.destination-buffer-km=3`, `fallback.timeout-ms`, `dedup.auto-merge=0.85`, `dedup.review-min=0.65`, `google.ttl-days=30`, `recommendations.seed.enabled=false`, `recommendations.seed.min-score=0.8`.

---

# Fases em ordem de implementação

Regra de camadas (ArchUnit, `ArchitectureFitnessTest`): `domain` não depende de `infrastructure`, `application`, JPA nem Spring Web; `application` não depende de `infrastructure`. Toda fase termina com `./mvnw test -Dtest=ArchitectureFitnessTest` verde.
Migrations: `develop` já tem V23–V25 (login, papéis e curador). As migrations desta feature começam em **V26**.

## Fase 1 — Esquema e herança dos dados da V1 (V26, V27, V28)

```gherkin
# language: pt
Funcionalidade: Proveniência e herança dos lugares da V1
  Para saber de onde vem cada lugar e herdar o que a V1 já guardou
  Como time de backend do Voy!
  Quero origem, vínculos externos, is_local e TTL do Google na tabela place

  Contexto:
    Dado o banco com as migrations até V25 aplicadas
    E existem lugares da V1 em registration.place originados do Google

  Cenário: Herdar todas as linhas da V1 marcadas com origem Google
    Quando a migration V26 é aplicada
    Então toda linha existente em place tem origin = "GOOGLE"
    E nenhuma linha foi apagada nem teve google_place_id alterado
    E is_local = false e em_observacao = false nas linhas herdadas
    E a contagem de linhas antes e depois da migration é idêntica

  Cenário: Linhas herdadas já nascem como "stale" para a revalidação mensal
    Quando a migration V26 é aplicada
    Então google_synced_at é a created_date da linha (ou nulo se não houver)
    E google_expires_at é google_synced_at + 30 dias (nulo conta como expirado)
    E nenhuma linha é removida por estar expirada

  Cenário: Visibilidade padrão é publicada
    Quando a migration V26 é aplicada
    Então toda linha tem visibility = "PUBLISHED"

Funcionalidade: Vínculos externos por fonte (place_source_link)
  Cenário: Backfill dos IDs do Google como vínculos
    Dado uma linha de place com google_place_id "ChIJ-abc"
    Quando a migration V27 é aplicada
    Então existe um place_source_link (source="GOOGLE", external_id="ChIJ-abc", place_id=<id>)
    E google_place_id continua preenchido em place (compatibilidade com a V1)

  Cenário: Um ID externo não aponta para dois lugares
    Dado um place_source_link (source="OSM", external_id="node/123")
    Quando tento inserir outro vínculo com a mesma fonte e o mesmo external_id
    Então o banco rejeita por unicidade (source, external_id)

  Cenário: Tripadvisor Location ID é guardado só como vínculo
    Quando salvo um vínculo (source="TRIPADVISOR", external_id="d123456")
    Então o vínculo é aceito
    E nenhuma nota, avaliação ou conteúdo do Tripadvisor é persistido em place

Funcionalidade: Destinos, quota e hotspots (configuração)
  Cenário: Tabelas de destino e quota existem com os parâmetros de lançamento
    Quando a migration V28 é aplicada
    Então existem destination, destination_quota, destination_peak_period, google_call_usage e tourist_hotspot
    E destination tem buffer_km (default 3) e default_radius_km (default 10)
    E destination_quota tem daily_google_calls e peak_multiplier (entre 2.5 e 3.0)
    E google_call_usage é única por (destination_id, usage_date)
```

**Landing**
- `src/main/resources/db/migration/V26__v2_place_provenance.sql`: `origin` (OSM, FSQ_OS, CADASTUR, CURATOR, GOOGLE; backfill `GOOGLE` + `NOT NULL`), `is_local BOOLEAN NOT NULL DEFAULT FALSE`, `em_observacao BOOLEAN NOT NULL DEFAULT FALSE`, `visibility` (PUBLISHED | PENDING_REVIEW), `merged_into_id` (auto-referência), `category`, `is_chain`, `destination_id` (nulo), `google_synced_at`, `google_expires_at`, `expires_at` (lugares de último recurso). Colunas de coordenada e `google_place_id` seguem como estão.
- `V27__create_place_source_link.sql`: `place_source_link(id, place_id FK, source, external_id, confidence, linked_at, UNIQUE(source, external_id))` + backfill GOOGLE.
- `V28__create_destination_quota_hotspot.sql`: `destination` (slug, nome, centroide, `polygon_geojson`, `buffer_km`, `default_radius_km`, `coverage_verified_at`), `destination_quota`, `destination_peak_period`, `google_call_usage`, `tourist_hotspot` (destino, nome, lat/lon, raio, peso). Sem seed de hotspots.
- `domain/entity`: `Place` (+ `origin`, `isLocal`, `inObservation`, `visibility`, TTL), enums `PlaceOrigin`, `PlaceVisibility`, `SourceLink`, `Destination`, `DestinationQuota`.
- `domain/repository`: `PlaceSourceLinkRepository`, `DestinationRepository`.
- `infrastructure/model` + `jpa` + `relational`: `PlaceModel` (colunas novas + construtor/`toDomain`), `PlaceSourceLinkModel`, `DestinationModel`, repositórios JPA/Relational correspondentes.
- Testes: `PlaceModelTest` (mapeamento), IT de migration (contagem antes/depois, origem, unicidade), `ArchitectureFitnessTest`.

---

## Fase 2 — Ingestão da base aberta e resolução de entidades (V29)

```gherkin
# language: pt
Funcionalidade: Ingestão de OSM, FSQ OS Places e Cadastur como lugares reais
  Contexto:
    Dado o destino "gramado-canela" com polígono carregado do limite administrativo do OSM
    E o buffer do destino é 3 km

  Cenário: Persistir registros de OSM e FSQ OS como linhas de place
    Dado um extrato regional do OSM e a release do FSQ OS Places (Apache 2.0)
    Quando o OpenDataSyncJob roda para "gramado-canela"
    Então cada registro dentro do polígono + 3 km vira uma linha em place com nome, latitude, longitude e category
    E origin é "OSM" ou "FSQ_OS" conforme a fonte
    E um place_source_link guarda (source, external_id) de cada registro
    E is_local = false (nenhuma fonte aberta prova "local" sozinha)

  Cenário: Cadastur persistido como base real
    Quando o CadasturSyncJob importa os prestadores cadastrados do destino
    Então cada prestador vira linha em place com origin = "CADASTUR" e vínculo em place_source_link

  Cenário: Registros fora do destino não entram
    Dado um registro do OSM a 40 km do polígono
    Quando o OpenDataSyncJob roda
    Então o registro não é persistido

  Cenário: A ingestão é idempotente
    Dado que o OpenDataSyncJob já rodou para o destino
    Quando ele roda de novo com a mesma release
    Então nenhuma linha duplicada é criada
    E os vínculos existentes são atualizados por (source, external_id)

  Cenário: APIs pagas nunca são ingeridas em lote
    Quando qualquer job de ingestão roda
    Então Google Places, Tripadvisor e a Foursquare Places API paga não são chamados
    E só o dataset aberto do FSQ OS Places é lido

Funcionalidade: Resolução de entidades (deduplicação)
  Esquema do Cenário: Decisão por faixa de score
    Dado dois registros candidatos com score de pareamento <score>
    Quando o EntityResolutionJob processa o par
    Então o resultado é <resultado>

    Exemplos:
      | score | resultado                                                                  |
      | 0.92  | fusão automática: um place sobrevive e o outro recebe merged_into_id       |
      | 0.85  | fusão automática (limite inferior inclusivo)                                |
      | 0.84  | par vai para a fila de revisão manual (PENDING_REVIEW)                      |
      | 0.65  | par vai para a fila de revisão manual (limite inferior inclusivo)           |
      | 0.64  | rejeitado: os dois permanecem como lugares separados                        |

  Cenário: Fusão automática preserva todos os vínculos
    Dado um registro OSM e um FSQ OS com score 0.90
    Quando o par é fundido
    Então o place sobrevivente passa a ter os dois place_source_link
    E nenhum vínculo é perdido nem duplicado

  Cenário: Par em revisão manual fica oculto da API pública
    Dado um registro recém-ingerido que forma um par com score 0.72 com outro
    Quando o par entra na fila (place_dedup_candidate.state = PENDING_REVIEW)
    Então o registro recém-ingerido fica com visibility = "PENDING_REVIEW"
    E ele não aparece em GET /v1/places, /discover nem /recommendations
    E um lugar já publicado do par não é despublicado

  Cenário: Resolver a fila manualmente
    Dado um par PENDING_REVIEW
    Quando um admin chama POST /v1/admin/places/dedup/{id}/resolve com "MERGE"
    Então os lugares são fundidos e o resultado fica visível
    Quando o admin escolhe "KEEP_SEPARATE"
    Então ambos ficam PUBLISHED como lugares distintos
    E resolver um par já resolvido retorna 409

  Cenário: O enriquecimento do Google nunca cria linha duplicada
    Dado um lugar com origin "OSM" e vínculo ao google_place_id "ChIJ-xyz"
    Quando o Google devolve detalhes desse mesmo ID
    Então o lugar existente é atualizado e origin continua "OSM"
    E nenhuma linha nova é criada em place
```

**Landing**
- `V29__create_place_dedup_candidate.sql`: `place_dedup_candidate(id, place_a_id, place_b_id, score, state, created_at, resolved_by, resolved_at, UNIQUE(least, greatest))`.
- `domain/ports`: `OpenDataSourcePort` (OSM, FSQ OS, Cadastur, lê por polígono); `domain/repository`: `DedupCandidateRepository`.
- `domain/service`: `EntityResolutionService` (score = similaridade de nome normalizado + distância + categoria; pesos em config, limiares `0,85`/`0,65`), `OpenDataIngestionService`, `PlaceDedupResolveUseCase`. Um normalizador de nome novo em `domain` (o `SponsorKeyNormalizer` fica em `infrastructure` e não pode ser usado pelo domain).
- `domain/service/PlacePersistService` / `PlaceEnrichmentService`: upsert por vínculo; enriquecimento preserva `origin`.
- `infrastructure/ingestion`: adapters `OsmExtractAdapter`, `FsqOsPlacesAdapter`, `CadasturAdapter` convertem o arquivo nativo (OSM Overpass JSON / GeoJSON / PBF quando o arquivo for PBF; FSQ OS JSON nativo / Parquet quando o arquivo for Parquet; Cadastur CSV) para o contrato `{externalId, name, latitude, longitude, category, address}` mais `brand`/`chains` e `tripadvisorLocationId`. O JSON simplificado continua aceito. Sem chamar API paga. `OpenPlaceRecord` carrega esses campos extras. `jobs/OpenDataSyncJob`, `CadasturSyncJob`, `EntityResolutionJob` com `@Scheduled` atrás de `VOY_JOBS_ENABLED`.
- Ingestão grava `is_chain=true` quando OSM tem `brand`/`brand:wikidata` ou FSQ OS tem `chains` não vazio; senão `false`. Cadastur sempre `false`. Reingest atualiza `is_chain` a partir da fonte. Curadoria não altera `is_chain`.
- Ingestão preenche `place_tripadvisor_mapping` quando o registro traz `tripadvisorLocationId` (OSM `ref:tripadvisor`/`tripadvisor`, FSQ se o campo existir). Sem ID, não cria mapeamento.
- `application/controller`: `PlaceDedupAdminController` + request/response; OpenAPI.
- Testes: `EntityResolutionServiceTest` (tabela de limiares, incluindo 0,85/0,84/0,65/0,64), `OpenDataIngestionServiceTest` (idempotência, fora do polígono), IT de visibilidade (par oculto nas 3 listas), `ArchitectureFitnessTest`.

---

## Fase 3 — Curadores: login e último recurso (V25 no develop)

```gherkin
# language: pt
Funcionalidade: Curadoria como prova de "lugar local"
  Contexto:
    Dado a tabela curator (V25 do login) sem seed de lançamento
    E o admin cria curadores pelo endpoint `POST /v1/admin/curators`
    E cada curador é um usuário existente em registration.user

  Cenário: Curador autenticado indica um lugar
    Dado um curador logado
    Quando ele envia POST /v1/curators/places com o lugar e o veredito "LOCAL"
    Então o lugar é criado (origin "CURATOR") ou vinculado se já existir
    E place.is_local passa a true
    E um place_curation registra curador, veredito, nota e data
    E o LocalScore do lugar é recalculado
    E a resposta é 201

  Cenário: Curador exige login
    Quando alguém sem usuário identificado chama POST /v1/curators/places
    Então a resposta é 401

  Cenário: Usuário comum não é curador
    Dado um usuário logado sem registro ativo em curator
    Quando ele chama POST /v1/curators/places
    Então a resposta é 403

  Cenário: Indicação em lugar já conhecido não duplica
    Dado um lugar OSM/FSQ OS já persistido no mesmo local
    Quando um curador o indica
    Então a indicação vincula ao place existente (sem nova linha)
    E origin do lugar existente é preservada

  Cenário: Curadoria é último recurso, não pipeline principal
    Dado uma área sem cobertura suficiente da base automática
    Quando o relatório de cobertura do destino lista a lacuna
    Então a lacuna é sinalizada para curadoria manual
    E nenhum lugar é criado automaticamente pela curadoria sem ação de um curador
```

**Landing**
- Reuso de `V25__curator.sql` do login: `curator` e `place_curation`. Sem seed de lançamento; o admin cria curadores em `POST /v1/admin/curators`.
- `domain`: `Curator`, `PlaceCuration`, `CuratorRepository`, `CurationService` / `CurationUseCase` (usa `CurrentUserPort`), exceções `CuratorNotAuthorizedException`.
- `infrastructure`: models/JPA/Relational de curator; `application`: `CuratorPlaceController` + `CuratorPlaceRequest`; `ExceptionHandlerAdvice` (401/403/409); `messages*.properties`.
- Testes: `CurationServiceTest`, `CuratorPlaceControllerTest` (201/401/403/409), IT de recálculo ao curar, `ArchitectureFitnessTest`.

---

## Fase 4 — LocalScore, exclusões duras e ordenação (V30)

Fórmula de seis sinais: `LocalScore = 0,30·curator + 0,25·localShare + 0,15·hotspot + 0,10·saves + 0,10·hidden + 0,10·value`, cada sinal em [0,1]. **No MVP `localShare` e `saves` valem 0 e ficam inativos (first-party fora do MVP).** `hotspot` = `1 − e^(−d/d0)` (d = distância ao ponto turístico mais próximo de `tourist_hotspot`; `d0` ≈ 800 m, em config, conforme Proposta de arquitetura no Notion). **Nenhum sinal persistido é derivado de dado do Google ou do Tripadvisor.** `hidden` e `value` continuam usando `is_chain` (rede ⇒ 0). As zonas em `tourist_hotspot` vêm do job de derivação OSM (`OSM_DERIVED`); linhas `MANUAL` só existem se alguém as inserir fora deste pipeline — este plano **não** cria lista manual nem seed.

```gherkin
# language: pt
Funcionalidade: Cálculo do LocalScore com seis sinais
  Cenário: Sinais first-party inativos no MVP
    Dado um lugar com curator = 1, hotspot = 0.8, hidden = 0.5, value = 0.5
    Quando o LocalScoreCalculator calcula
    Então localShare e saves entram como 0
    E o score bruto é 0,30·1 + 0,15·0,8 + 0,10·0,5 + 0,10·0,5 = 0,52, sem arredondar antes da normalização
    E os seis sinais ficam gravados em local_score_signals

  Cenário: Score normalizado sobre os sinais ativos (para o corte de 0,8 fazer sentido)
    Dado que a soma dos pesos ativos no MVP é 0,65
    Quando o score é calculado
    Então local_score = score_bruto / 0,65, limitado a [0,1], arredondado só no valor normalizado
    E um lugar com todos os sinais ativos no máximo chega a 1,0 e pode superar o corte de 0,8 do seed (ver "Pontos em aberto", item 1)

  Cenário: Hotspot mede afastamento dos pontos turísticos
    Dado um lugar a 50 m de um ponto turístico e outro a 2 km
    Quando o sinal hotspot é calculado
    Então o lugar mais afastado tem hotspot maior que o mais próximo

  Cenário: Dado do Google nunca vira feature derivada
    Dado um lugar cujos únicos dados são rating e userRatingsTotal do Google
    Quando o LocalScoreRecomputeJob roda
    Então hidden e value não usam rating, volume de avaliações, preço nem fotos do Google
    E local_score é nulo para lugar sem nenhum sinal de fonte persistível
    E o recálculo limpa um local_score antigo quando todos os sinais persistíveis somem

Funcionalidade: Exclusões duras em todas as listas
  Esquema do Cenário: Lista aplica as mesmas exclusões
    Dado um lugar excluído por regra dura (ex.: PENDING_REVIEW, fechado permanentemente, sem coordenadas válidas)
    Quando consulto <lista>
    Então o lugar não aparece

    Exemplos:
      | lista                          |
      | GET /v1/places                 |
      | GET /v1/places/discover        |
      | GET /v1/places/recommendations |

  Cenário: Resultado de último recurso também passa pelas exclusões
    Dado um resultado do Google que cai numa regra dura
    Quando a página é montada
    Então ele é descartado antes da resposta

Funcionalidade: Ordenação "próximos" = distância como filtro + relevância local
  Cenário: Distância é filtro duro, não critério de ordem principal
    Dado um lugar local a 11 km e raio 10 km
    Quando consulto /discover
    Então o lugar não aparece (a distância real é rechecada, o raio não é só preferência)

  Cenário: Ordem dos grupos
    Dado lugares locais, lugares não locais e lugares em observação dentro do raio
    Quando consulto /discover
    Então vêm primeiro os is_local por LocalScore decrescente e depois distância
    E depois os demais por LocalScore (nulo por último) e distância
    E por fim os "em observação", ordenados por hotspot decrescente e depois distância

  Cenário: Lugar em observação nunca sobe na lista
    Dado um lugar em_observacao = true com hotspot alto
    Quando consulto /discover
    Então ele aparece depois de todos os que não estão em observação
```

**Landing**
- `V30__add_local_score.sql`: `local_score NUMERIC(4,3)`, `local_score_signals JSONB`, `local_score_updated_at`, índices por (`visibility`, `latitude`, `longitude`).
- `domain/service`: `LocalScoreCalculator` (pesos e `d0` em config), `HardExclusionPolicy` (conjunto único de regras reaproveitado por todas as listas), ordenação em `LocalRelevanceComparator`.
- `domain/service/GetNearbyPlacesService` (V1) e `GetRecommendedPlacesService`: só chamam `HardExclusionPolicy` (sem mexer em paginação/raio).
- `PlaceRepository` / JPA / Relational: queries por raio já filtrando `visibility = 'PUBLISHED'` e `merged_into_id IS NULL`; `jobs/LocalScoreRecomputeJob`.
- Testes: `LocalScoreCalculatorTest` (pesos, sinais inativos, hotspot, sem Google), `HardExclusionPolicyTest`, `LocalRelevanceComparatorTest`, IT nas 3 listas, `ArchitectureFitnessTest`.

---

## Fase 5 — Discover, quota por destino, fallback Google/Tripadvisor e revalidação mensal (V31, V32)

```gherkin
# language: pt
Funcionalidade: GET /v1/places/discover lê primeiro da base própria
  Cenário: Página cheia só com a base própria
    Dado 25 lugares publicados da base própria dentro de 10 km
    Quando chamo GET /v1/places/discover sem radius
    Então o raio usado é 10 000 m
    E recebo 20 lugares e um nextPageToken
    E nenhuma chamada ao Google é feita

  Cenário: Buffer de 3 km no polígono do destino
    Dado um usuário a 2,5 km fora do polígono de "gramado-canela"
    Quando chamo /discover
    Então o destino é resolvido como "gramado-canela" (dentro do buffer de 3 km)
    E um usuário a 3,5 km fora do polígono não resolve nenhum destino

  Cenário: Parâmetros inválidos
    Quando chamo /discover sem latitude ou longitude
    Então a resposta é 400

  Cenário: Nada encontrado
    Dado nenhum lugar no raio e fallback indisponível
    Quando chamo /discover
    Então a resposta é 204

Funcionalidade: Quota diária do Google por destino
  Cenário: Config inicial de Gramado/Canela
    Dado a migration V31 aplicada
    Então destination_quota de "gramado-canela" tem daily_google_calls = 150 e peak_multiplier = 2.5
    E em período de pico o teto efetivo é 375 (2,5×) e nunca passa de 450 (3×)

  Cenário: Consumo atômico
    Dado 149 chamadas consumidas hoje
    Quando duas requisições tentam consumir ao mesmo tempo
    Então exatamente uma consegue (a 150ª) e a outra recebe "quota esgotada"

  Cenário: Destino sem configuração de quota
    Dado uma coordenada fora de qualquer destino configurado
    Quando a página fica incompleta
    Então nenhuma chamada ao Google é feita e o banco responde sozinho

Funcionalidade: Último recurso no Google (nunca descoberta principal)
  Cenário: Página incompleta dispara o Google
    Dado 8 lugares na base própria e quota disponível
    Quando chamo /discover
    Então o GoogleFallbackService consulta o Google primeiro
    E os lugares retornados passam por HardExclusionPolicy
    E são marcados lastResort = true e origin = "GOOGLE" na resposta (transparência)
    E são persistidos com expires_at e google_expires_at = agora + 30 dias
    E lugares que já existem na base (por vínculo) são atualizados, nunca duplicados

  Cenário: Tripadvisor só para nota
    Dado um resultado do Google cujo place tem mapeamento Tripadvisor
    Quando o fallback busca a nota
    Então a nota do Tripadvisor é usada só para ordenar/exibir na resposta
    E nenhuma nota ou conteúdo do Tripadvisor é persistido (só o Location ID no mapeamento)

  Cenário: Sem mapeamento o fallback segue sem Tripadvisor
    Dado um resultado do Google sem linha em place_tripadvisor_mapping
    Quando o fallback monta a página
    Então o Tripadvisor não é chamado
    E a lista segue com os dados do Google e da base própria

  Esquema do Cenário: Falha do último recurso não derruba a lista
    Dado que o Google responde com <falha>
    Quando chamo /discover
    Então a resposta é 200 com os resultados do banco
    E nenhum erro do Google é repassado ao cliente

    Exemplos:
      | falha                              |
      | timeout                            |
      | OVER_QUERY_LIMIT                   |
      | REQUEST_DENIED                     |
      | quota diária do destino esgotada   |

Funcionalidade: TTL de 30 dias e revalidação mensal sem deleção
  Cenário: Dado expirado continua sendo servido (stale-while-revalidate)
    Dado um lugar com google_expires_at no passado
    Quando consulto /discover
    Então o lugar continua na lista (nada é apagado)
    E os campos do Google dele são tratados como stale

  Cenário: Script mensal revalida
    Dado lugares com google_expires_at vencido
    Quando o GoogleRevalidationJob roda
    Então ele busca detalhes pelo vínculo GOOGLE (respeitando a quota do destino)
    E atualiza só os campos do Google e google_synced_at / google_expires_at (+30 dias)
    E grava o permanently_closed atual do Google, inclusive reabrindo um lugar que voltou a OPERATIONAL
    E status ausente mantém o permanently_closed gravado
    E origin e vínculos não mudam
    E se a chamada falhar, o lugar continua como está e entra na próxima execução

  Cenário: Geocodificação de lugar conhecido sem coordenadas
    Dado um lugar da base própria sem coordenadas
    Quando o job de enriquecimento roda
    Então o Google (getPlaceFromText) é usado só para geocodificar esse lugar existente
    E nenhum lugar novo é descoberto por esse caminho
```

**Landing**
- `V31__seed_destination_quota_gramado_canela.sql`: destino `gramado-canela` + `destination_quota(150, 2.5)` + períodos de pico (dezembro/Natal Luz, julho, feriados prolongados) em `destination_peak_period`.
- `V32__backfill_place_destination.sql`: preenche `destination_id` das linhas já gravadas.
- `domain/usecase`: `DiscoverPlacesUseCase`; `domain/service`: `DiscoverPlacesService`, `GoogleFallbackService` (ordem Google → Tripadvisor score-only, timeout configurável, try/catch que sempre cai para o banco), `GoogleRevalidationService`, `DestinationResolver` (polígono + buffer).
- `domain/ports`: `DestinationQuotaPort` (`tryConsume(destinationId, date)` atômico), `TripadvisorPort`; `GooglePlacesPort` já tem o necessário.
- `infrastructure`: `JpaDestinationQuotaAdapter` (`INSERT … ON CONFLICT DO UPDATE … WHERE calls < limite RETURNING`), `TripadvisorApiClient` + adapter (+ mock), `jobs/GoogleRevalidationJob`.
- Tripadvisor Terra: `TripadvisorApiClient` chama `https://terra.tripadvisor.com/api/locations/{id}?version=1` com header `X-API-Key`. Sem chave `key` na query.
- Google V2 fallback usa um `GeoApiContext` próprio (connect 2 s, read 3 s, 0 retries). A V1 permanece em 5 s / 10 s / 1 retry.
- O orçamento inteiro do fallback é `voy.places.fallback.timeout-ms` (default 5000), cobrindo Google, persistência, foto da primeira página e nota Tripadvisor. O pool Google do fallback tem 8 threads.
- Resultado de último recurso busca a foto de lista só das linhas que entram na página atual, depois da ordenação e da paginação, dentro do orçamento restante.
- Upsert preenche `principal_photo` e `google_types` quando a linha atual está vazia. Status fechado explícito do Google (`CLOSED_PERMANENTLY` ou aberto/`OPERATIONAL`) atualiza `permanently_closed`; status ausente não reabre uma linha fechada. Fallback fecha uma linha existente quando o hit do Google vem fechado e não cria linha nova fechada. O casamento com a base própria ignora linha cujo `google_place_id` ou vínculo Google já aponta para outro id e ignora linha não publicada (`PENDING_REVIEW` ou outra visibilidade oculta); entre várias linhas publicadas com o mesmo nome normalizado a até 50 m, fica a mais próxima e, em empate de distância, o menor id. O upsert nunca troca um `google_place_id` já gravado por outro diferente. `findExisting` e a curadoria seguem `merged_into_id` até o sobrevivente publicado; sobrevivente ausente ou não publicado não casa. Na fusão, se o sobrevivente não tem `google_place_id`, o id sai primeiro da linha absorvida e passa ao sobrevivente. A curadoria usa o mesmo casamento da base própria. V43 move `google_place_id` já absorvido para o sobrevivente imediato quando este está vazio. V44 segue a cadeia `merged_into_id` até o sobrevivente sem fusão e faz o mesmo movimento. V45 move o vínculo Google desses ids para o sobrevivente. Um lookup exato por id, `google_place_id` ou vínculo Google numa linha não fundida e não publicada ainda devolve essa linha para o upsert, sem criar outra com o mesmo `google_place_id`. Se o Google id está numa linha absorvida cujo sobrevivente falta, está oculto ou cicla, o upsert não devolve nem grava essa linha absorvida. O matcher consulta só candidatas publicadas, não absorvidas e não Google numa caixa de 50 m. A reingestão resolve o sobrevivente publicado antes de gravar. Na fusão, o mapeamento Tripadvisor passa ao sobrevivente só se este ainda não tiver um. A página 2 da V1 aplica as exclusões duras aos ids pendentes recarregados. A revalidação mensal ignora linha absorvida ou não publicada. O matcher compara só o nome normalizado, inclusive maiúsculas e acentos, dentro da caixa de 50 m. Vínculo de curador sem sobrevivente publicado conflita e não cria linha nova. O mapeamento Tripadvisor do curador grava no sobrevivente publicado. A geocodificação de coordenada ausente ignora linha absorvida ou não publicada. `placeType` OSM e Google usam a mesma tabela (`attraction` → `tourist_attraction`). O sinal de hotspot entra inteiro no score bruto e só o normalizado é arredondado. Leitura remota de arquivo aberto só aceita hosts de `voy.opendata.allowed-hosts`, inclusive em cada redirect, sem seguir redirect automaticamente. Página 1 do discover nunca falha por teto de snapshot: snapshots expirados ou mais antigos saem para abrir vaga e, se ainda não houver vaga, a página 1 volta 200 sem `nextPageToken`. Hit fechado do Google usa o nome e o endereço já cortados antes do casamento. Nome sem `[a-z0-9]` cai para dobra Unicode de letras de qualquer escrita e não casa quando as duas chaves ficam vazias. A curadoria pontua só hotspots do destino do lugar. `GET /v1/places` mantém o contrato V1 (token 400, raio padrão 5 km, paginação) mesmo com `voy.places.v2.nearby-enabled=true`. A consulta nearby rejeita só o par `(0,0)`.
- O recálculo de LocalScore limpa o score quando o lugar perde todos os sinais persistíveis.
- `GooglePlacesAdapterMock` implementa `getNearbyPlacesWithoutPhotos` e `fetchListPhoto`.
- `application`: `PlaceController` (`GET /discover`, flag `voy.places.v2.nearby-enabled` para `GET /v1/places`), campos aditivos em `PlaceResponse`, OpenAPI.
- Testes: `DiscoverPlacesServiceTest`, `GoogleFallbackServiceTest` (falhas/timeout/quota), `DestinationQuotaAdapterIT` (concorrência), `GoogleRevalidationServiceTest`, `PlaceControllerIntegrationTest` (200/204/400), `ApiDocumentationValidatorTest`, `ArchitectureFitnessTest`.

---

## Fase 6 — Recomendações (só patrocinados + seed V2.1) e verificação pré-lançamento

```gherkin
# language: pt
Funcionalidade: GET /v1/places/recommendations continua só de patrocinados
  Cenário: Sem seed, só patrocinados ativos
    Dado recommendations.seed.enabled = false
    Quando chamo GET /v1/places/recommendations
    Então só aparecem patrocinados ativos (status, janela start/end_recommendation válida)
    E a ordem é ranking (nulos por último) e depois distância
    E lugares orgânicos nunca aparecem aqui

  Cenário: Lugares orgânicos vivem em /discover
    Dado um lugar local sem patrocínio
    Quando consulto /recommendations
    Então ele não aparece
    Quando consulto /discover
    Então ele aparece conforme o LocalScore

Funcionalidade: Seed V2.1 temporário de preenchimento
  Cenário: Preencher quando há poucos patrocinados
    Dado recommendations.seed.enabled = true
    E existem menos patrocinados ativos do que o mínimo configurado
    Quando chamo /recommendations
    Então os patrocinados vêm primeiro, na ordem de ranking
    E o restante é completado por lugares com local_score > 0,8 (is_local, publicados, sem exclusão dura)
    E cada item do seed traz recommendationType = "VOY_RECOMMENDED" (selo "recomendado pelo Voy!")
    E patrocinados trazem recommendationType = "SPONSORED"

  Cenário: Lugar com score exatamente 0,8 não entra
    Dado um lugar com local_score = 0,80
    Quando o seed é montado
    Então o lugar não é incluído (o corte é estritamente maior que 0,8)

  Cenário: Seed some sozinho quando o inventário patrocinado cresce
    Dado patrocinados ativos suficientes
    Quando chamo /recommendations
    Então nenhum item VOY_RECOMMENDED aparece

  Cenário: Seed nunca desloca patrocinado
    Dado um patrocinado distante e um lugar de seed mais próximo
    Quando a lista é montada
    Então o patrocinado continua antes do seed

Funcionalidade: Verificação de cobertura antes de lançar cada destino
  Cenário: Amostra de cobertura obrigatória
    Dado um destino novo configurado
    Quando o relatório de cobertura mede OSM, FSQ OS e Cadastur
    Então uma única fonte aberta ingerida com sucesso (taxa > 0) basta para gravar coverage_verified_at
    E as taxas das três fontes continuam registradas
    E destino vazio não carimba cobertura
    E sem coverage_verified_at o destino não pode habilitar o fallback do Google nem o seed

  Cenário: V2 funciona para qualquer destino
    Dado um destino fora de Gramado/Canela com polígono, quota e cobertura verificada
    Quando chamo /discover dentro dele
    Então o comportamento é o mesmo, sem regra específica de Gramado/Canela no código

  Cenário: Gramado/Canela é só a área de lançamento
    Então nenhuma classe de domain referencia "Gramado" ou "Canela" (só config/seed)
```

**Landing**
- `domain/service`: `GetRecommendedPlacesService` (delegar ao `RecommendationSeedPolicy`), `RecommendationSeedPolicy` (consulta `PlaceRepository` por `local_score > :minScore`), `CoverageReportService` (+ job/CLI do relatório por destino); `domain/entity/Place` / `application/.../PlaceResponse` (`recommendationType`).
- Config: `recommendations.seed.*` (default desligado). Sem migration nova.
- Testes: `GetRecommendedPlacesServiceTest` (ampliar), `RecommendationSeedPolicyTest` (limite 0,8 estrito), `RecommendedPlacesIntegrationTest` (ampliar), `CoverageReportServiceTest`, `ArchitectureFitnessTest` (+ regra: domain sem string "Gramado"/"Canela" em código de produção, via teste simples de varredura).

---

## Fase 7 — Decisões do dono de 21/12/2026 (V26–V42)

```gherkin
# language: pt
Funcionalidade: Zonas turísticas derivadas do OSM
  Cenário: Cluster de atrações e mirante isolado viram duas zonas
    Dado lugares OSM attraction agrupados a menos de 300 m e um viewpoint isolado no mesmo destino
    Quando o TouristHotspotDerivationJob roda
    Então nascem 2 zonas OSM_DERIVED
    E o centro é a média das coordenadas
    E o raio é a maior distância ao centro + 200 m, limitado entre 300 m e 1000 m
    E o peso é a contagem / 5 com teto 1
    E o nome é o do lugar mais central

  Cenário: Reexecução é idempotente e não mexe em MANUAL
    Dado uma zona MANUAL já gravada no destino
    Quando o job roda de novo
    Então as zonas OSM_DERIVED são apagadas e recriadas na mesma transação
    E a linha MANUAL permanece

  Cenário: Recompute marca em_observacao
    Dado um lugar não local dentro do raio de uma zona derivada
    Quando o LocalScoreRecomputeJob roda
    Então em_observacao = true

Funcionalidade: Mapeamento Tripadvisor
  Cenário: Ingestão preenche o mapeamento a partir do OSM/FSQ
    Dado um registro OSM com ref:tripadvisor
    Quando a ingestão roda
    Então place_tripadvisor_mapping guarda o Location ID daquele place

  Cenário: Curador corrige o mapeamento
    Dado um curador autenticado
    Quando ele chama PUT /v1/curators/places/{placeId}/tripadvisor-mapping
    Então o Location ID é atualizado

  Cenário: Sem mapeamento o fallback não chama o Tripadvisor
    Dado um resultado Google sem mapeamento
    Quando o fallback roda
    Então TripadvisorPort não é consultado

Funcionalidade: Arquivos nativos na borda
  Cenário: Adapter OSM lê Overpass/GeoJSON e emite o contrato simplificado
    Dado um fixture nativo OSM com tourism=attraction, brand e ref:tripadvisor
    Quando o OsmExtractAdapter lê o arquivo
    Então cada registro sai com externalId, name, latitude, longitude, category, address, chain e tripadvisorLocationId

  Cenário: Adapter FSQ OS lê JSON nativo com chains
    Dado um fixture FSQ OS com chains preenchido
    Quando o FsqOsPlacesAdapter lê o arquivo
    Então chain = true no contrato simplificado

  Cenário: Adapter Cadastur lê CSV nativo
    Dado um fixture CSV do Cadastur
    Quando o CadasturAdapter lê o arquivo
    Então cada prestador sai no contrato simplificado com chain = false

Funcionalidade: is_chain na ingestão
  Cenário: OSM com brand vira is_chain
    Dado um registro OSM com brand
    Quando a ingestão persiste
    Então place.is_chain = true
    E hidden e value do LocalScore ficam 0

  Cenário: Cadastur nunca marca rede
    Quando um prestador Cadastur é ingerido
    Então is_chain = false
```

**Landing**
- `V36__tourist_hotspot_source.sql`: `tourist_hotspot.source` (`OSM_DERIVED`/`MANUAL`, default `MANUAL` nas linhas já existentes). Sem seed de zonas.
- `V37__place_tripadvisor_mapping.sql`: `place_tripadvisor_mapping(place_id PK/FK, tripadvisor_location_id, origin, updated_at)`. Sem conteúdo/nota do Tripadvisor.
- `V42__place_photos_unique_reference.sql`: índice único `(place_id, photo_reference)` em `place_photos` depois de apagar duplicatas, mantendo o menor `id`.
- `domain`: `TouristHotspot.source`, `OpenPlaceRecord` (+ `chain`, `tripadvisorLocationId`), `TripadvisorMapping`, `TripadvisorMappingRepository`, `TouristHotspotDerivationService` (single-link 300 m), `TripadvisorMappingService`.
- `infrastructure`: adapters nativos; `TouristHotspotDerivationJob` (`voy.jobs.tourist-hotspot.cron`, default `0 45 4 * * *`); persistência do mapeamento e de `source`.
- `application`: `PUT /v1/curators/places/{placeId}/tripadvisor-mapping`.
- Testes: `TouristHotspotDerivationIT` (2 zonas, idempotência, MANUAL intacto, recompute `em_observacao`); adapters com fixtures nativos pequenos; ingestão `is_chain`; `TripadvisorMappingIT`; cobertura com uma fonte só. Todos no schema migrado Postgres + Flyway (`voy_nearby_v2_it`).

## Criteria (cada item vira um check em `/speckit.lean-checks`)

1. V26–V44 aplicam sobre V25 sem erro; a contagem de linhas de `place` é a mesma antes e depois; toda linha V1 tem `origin = 'GOOGLE'`; nada é apagado. V42 deixa `place_photos` única por `(place_id, photo_reference)`. V43 e V44 movem `google_place_id` de linha absorvida para o sobrevivente publicado quando este está vazio, inclusive ao longo de `merged_into_id`.
2. `place_source_link` é única por (source, external_id); IDs do Google existentes viram vínculos; Tripadvisor guarda só o Location ID na tabela `place_tripadvisor_mapping`, preenchida na ingestão a partir de OSM/FSQ e corrigível pelo curador; sem mapeamento o fallback não chama o Tripadvisor.
3. `is_local` é campo dedicado em `place`; só vira `true` por prova de curador (first-party fora do MVP).
4. OSM, FSQ OS e Cadastur viram linhas reais em `place` (nome, lat/lon, category, origem); adapters de borda convertem arquivos nativos para o JSON simplificado; nenhum job de lote chama Google, Tripadvisor ou Foursquare pago; ingestão idempotente.
5. Dedup: score ≥ 0,85 funde; 0,65 ≤ score < 0,85 entra na fila e fica oculto da API pública; < 0,65 mantém separado; enriquecimento do Google nunca cria linha duplicada e preserva a origem.
6. LocalScore usa os seis sinais com pesos 0,30/0,25/0,15/0,10/0,10/0,10; `localShare` e `saves` valem 0 no MVP; o score bruto não é arredondado antes da normalização e só o valor normalizado é arredondado; o recálculo limpa `local_score` quando todos os sinais persistíveis somem; nenhum sinal persistido deriva de dado do Google/Tripadvisor; `is_chain` entra em `hidden`/`value` e é preenchido só na ingestão (OSM `brand`/`brand:wikidata` ou FSQ OS `chains`; Cadastur sempre false; curadoria nunca grava).
7. Distância é filtro duro (raio real rechecado); ordem: locais por LocalScore → demais → "em observação" por hotspot/distância; exclusões duras valem em `/v1/places`, `/discover` e `/recommendations`; zonas `OSM_DERIVED` nascem do clustering OSM (attraction/viewpoint/museum/theme_park, single-link 300 m) sem lista manual nem seed.
8. TTL de 30 dias em todos os campos do Google; expirado continua sendo servido; `GoogleRevalidationJob` mensal atualiza sem apagar; status Google explícito atualiza `permanently_closed` no enriquecimento, na revalidação e no upsert (`CLOSED_PERMANENTLY` fecha; `OPERATIONAL` ou aberto explícito reabre); status ausente mantém o valor gravado.
9. Página incompleta dispara o Google (primeiro) e o Tripadvisor Terra (só nota, header `X-API-Key`, `terra.tripadvisor.com/api/locations/{id}?version=1`, e só com Location ID mapeado); o fallback V2 usa contexto Google 2 s / 3 s / 0 retries e o orçamento inteiro de 5 s; a V1 permanece 5 s / 10 s / 1 retry; falha/timeout/quota ⇒ 200 com resultados do banco; resultado de último recurso é transparente, passa pelas exclusões duras, busca a foto só das linhas da página atual depois da ordenação e da paginação, e é persistido com expiração; hit fechado que casa com linha aberta existente marca a linha como fechada e some da resposta; hit fechado novo não é persistido; o casamento com a base própria ignora linha cujo `google_place_id` ou vínculo Google já aponta para outro id e ignora linha não publicada (`PENDING_REVIEW` ou outra visibilidade oculta; visibilidade nula conta como publicada); entre várias linhas publicadas com o mesmo nome a até 50 m fica a mais próxima e, em empate, o menor id; o upsert nunca troca um `google_place_id` já gravado por outro diferente; um hit Google numa linha absorvida atualiza ou fecha o sobrevivente publicado; sobrevivente ausente, em ciclo ou não publicado não casa; lookup exato numa linha não fundida e não publicada ainda devolve essa linha para o upsert.
10. Quota por destino em tabela: Gramado/Canela 150/dia, pico 2,5×–3× (375–450), consumo atômico; destino sem quota não chama o Google.
11. Curador exige login (401/403); curadores nascem pelo endpoint de admin, sem seed; curadoria registrada em `place_curation`; curador pode corrigir o mapeamento Tripadvisor.
12. Raio padrão da V2 = 10 km; buffer de 3 km no polígono do destino; a V1 mantém 5 km e sua paginação.
13. `/recommendations` só devolve patrocinados com a flag desligada; com a flag ligada, completa com `local_score > 0,8` rotulado `VOY_RECOMMENDED`; orgânicos ficam em `/discover`.
14. Selo de cobertura (`coverage_verified_at`) com **uma** fonte aberta ingerida com sucesso; destino vazio não carimba; fallback/seed exigem o selo; nenhum código de produção de `domain` referencia Gramado/Canela.
15. `./mvnw test -Dtest=ArchitectureFitnessTest` e `ApiDocumentationValidatorTest` verdes; OpenAPI documenta os endpoints novos.
16. Os 8 jobs de lote (`OpenDataSyncJob`, `CadasturSyncJob`, `EntityResolutionJob`, `DestinationBackfillJob`, `TouristHotspotDerivationJob`, `LocalScoreRecomputeJob`, `CoverageReportJob`, `GoogleRevalidationJob`) disparam por `@Scheduled` atrás de `voy.jobs.enabled` / `VOY_JOBS_ENABLED`, default desligado, ligado só em produção, com crons configuráveis. O job de zonas roda depois da ingestão OSM e antes do recompute.

## Fora do escopo
Dados first-party (saves, check-ins, avaliações próprias), sinais `localShare`/`saves` ativos, mudança da V1 em produção, app mobile, UI de curadoria, patrocínio dentro de `/discover`, revisão jurídica dos termos do Google (apenas a regra de não derivar/persistir features), lista manual ou seed de `tourist_hotspot`.

## Decisões do dono fechadas em 21/12/2026
- Zonas turísticas automáticas a partir do OSM (`7912476936`)
- Tripadvisor Location ID em tabela de mapeamento (`7912608991`)
- Arquivos nativos convertidos na borda (`7912609407`)
- Selo de cobertura com uma fonte aberta (`7912610275`)
- `is_chain` preenchido na ingestão (`7912610676`)

## Pontos em aberto (decidir antes de implementar; nenhum contradiz o comentário `7654957975`)
1. **Corte 0,8 × sinais inativos:** com `localShare` e `saves` em 0, o LocalScore bruto máximo é **0,65** e nenhum lugar passaria de 0,8. O plano assume **normalizar pelos pesos ativos** (÷ 0,65). Confirmar (ou baixar o corte do seed).
2. **Lista de exclusões duras:** o comentário diz "em todas as listas" mas não enumera as regras. O plano começa com: `PENDING_REVIEW`, `merged_into_id` preenchido, fechado permanentemente, sem coordenadas válidas, fora do raio. `is_chain` **não** é exclusão dura: entra só em `hidden`/`value`.
3. **Par em revisão manual:** o plano oculta o registro recém-ingerido e **não despublica** lugar já publicado do par. Confirmar.
4. **Buffer de 3 km:** interpretado como "o usuário/lugar dentro de polígono + 3 km pertence ao destino" (quota, TTL, cobertura). Se também deve limitar a lista de próximos, é só adicionar o filtro no `DiscoverPlacesService`.
5. **Polígono sem PostGIS:** o `pom.xml` não tem PostGIS/JTS; o plano guarda GeoJSON e faz ponto-no-polígono + buffer em Java puro. Trocar por PostGIS se o banco de produção já tiver a extensão.
6. **Agendamento dos jobs:** decidido em 20/12 — `@Scheduled` no próprio serviço, flag `VOY_JOBS_ENABLED` default off, crons configuráveis.
7. **Pesos do score de dedup** (nome/distância/categoria) e do sinal `curator` (hoje 1 com ao menos uma indicação `LOCAL`) ficam em config e precisam de calibração na amostra de cobertura.
8. **Login do curador:** reusa `CurrentUserPort`; confirmar que o mecanismo atual identifica o usuário também nos endpoints de curadoria.
9. **Servir dado stale >30 dias:** é a decisão registrada (stale-while-revalidate sem deleção); vale uma checagem jurídica à parte.

## Estrutura (resumo)
**7 fases / 16 critérios** em sequência: (1) esquema e herança V1 (V26–V28) → (2) ingestão aberta + dedup (V29) → (3) curadores (V25 do login) → (4) LocalScore + exclusões duras + ordenação (V30) → (5) discover + quota + fallback Google/Tripadvisor Terra + revalidação mensal (V31–V32, V42 fotos únicas) → (6) recomendações sponsored-only + seed V2.1 + cobertura pré-lançamento → (7) decisões de 21/12 (V36 zonas + source, V37 mapeamento Tripadvisor, adapters nativos, is_chain, selo com uma fonte).

