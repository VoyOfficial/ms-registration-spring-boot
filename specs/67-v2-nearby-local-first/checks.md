# Checks — V2 lugares próximos, base própria primeiro

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: V26–V42 aplicam sobre V25 sem erro; a contagem de linhas de `place` é a mesma antes e depois; toda linha V1 tem `origin = 'GOOGLE'`; nada é apagado. V42 deixa `place_photos` única por `(place_id, photo_reference)`.
  - Prova: `./mvnw test -Dtest=V2SchemaMigrationTest,PlaceModelTest`
- [x] C2: `place_source_link` é única por (source, external_id); IDs do Google existentes viram vínculos; Tripadvisor guarda só o Location ID em `place_tripadvisor_mapping`, preenchido na ingestão a partir de OSM/FSQ e corrigível pelo curador; sem mapeamento o fallback não chama o Tripadvisor.
  - Prova: `./mvnw test -Dtest=PlaceSourceLinkMigrationTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=TripadvisorMappingIT`
- [x] C3: `is_local` é campo dedicado em `place`; só vira `true` por prova de curador (first-party fora do MVP).
  - Prova: `./mvnw test -Dtest=CurationServiceTest,OpenDataIngestionServiceTest,IsLocalProvenanceTest,NearbyV2MigratedSchemaTest`
- [x] C4: OSM, FSQ OS e Cadastur viram linhas reais em `place` (nome, lat/lon, category, origem); adapters de borda convertem arquivos nativos (Overpass JSON, GeoJSON, OSM PBF, FSQ OS JSON, FSQ OS Parquet, Cadastur CSV) para o JSON simplificado; nenhum job de lote chama Google, Tripadvisor ou Foursquare pago; ingestão idempotente.
  - Prova: `./mvnw test -Dtest=NearbyV2OpenDataIngestPostgresTest,OpenDataIngestionBoundaryTest,NativeOpenDataAdapterTest,NativeOpenDataIngestPostgresTest`
- [x] C5: Dedup: score ≥ 0,85 funde; 0,65 ≤ score < 0,85 entra na fila e fica oculto da API pública; < 0,65 mantém separado; enriquecimento do Google nunca cria linha duplicada e preserva a origem.
  - Prova: `./mvnw test -Dtest=EntityResolutionFlowTest,EntityResolutionServiceTest,PlaceUpsertOriginTest,NearbyV2MigratedSchemaTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest`
- [x] C6: LocalScore usa os seis sinais com pesos 0,30/0,25/0,15/0,10/0,10/0,10; `localShare` e `saves` valem 0 no MVP; o score bruto não é arredondado antes da normalização e só o valor normalizado é arredondado; o recálculo limpa `local_score` quando todos os sinais persistíveis somem; nenhum sinal persistido deriva de dado do Google/Tripadvisor; `is_chain` entra em `hidden`/`value` e é preenchido só na ingestão (OSM `brand`/`brand:wikidata` ou FSQ OS `chains`; Cadastur sempre false; curadoria nunca grava).
  - Prova: `./mvnw test -Dtest=LocalScoreCalculatorTest,LocalScoreRecomputeJobTest,NearbyV2MigratedSchemaTest,IsChainIngestionPostgresTest,CurationServiceTest`
- [x] C7: Distância é filtro duro (raio real rechecado); ordem: locais por LocalScore → demais → "em observação" por hotspot/distância; exclusões duras valem em `/v1/places`, `/discover` e `/recommendations`; zonas `OSM_DERIVED` nascem do clustering OSM (attraction/viewpoint/museum/theme_park, single-link 300 m) sem lista manual nem seed.
  - Prova: `./mvnw test -Dtest=HardExclusionPolicyTest,LocalRelevanceComparatorTest,HardExclusionListsTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=TouristHotspotDerivationIT`
- [x] C8: TTL de 30 dias em todos os campos do Google; expirado continua sendo servido; `GoogleRevalidationJob` mensal atualiza sem apagar; status Google explícito atualiza `permanently_closed` no enriquecimento, na revalidação e no upsert (`CLOSED_PERMANENTLY` fecha; `OPERATIONAL` ou aberto explícito reabre); status ausente mantém o valor gravado; linhas da base própria com coordenada 0,0 são geocodificadas por nome + cidade, sem descobrir lugar novo.
  - Prova: `./mvnw test -Dtest=GoogleRevalidationJobTest,GoogleRevalidationServiceTest,DiscoverPlacesServiceTest,PlacePersistServiceTest,PlaceNearbyMappingTest,PlaceDetailsMappingTest,NearbyV2MigratedSchemaTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest`
- [x] C9: Página incompleta dispara o Google (primeiro) e o Tripadvisor Terra (só nota, `X-API-Key`, `/locations/{id}?version=1`, e só com Location ID mapeado); fallback V2 usa 2 s / 3 s / 0 retries e o orçamento inteiro de 5 s; V1 permanece 5 s / 10 s / 1 retry; falha/timeout/quota ⇒ 200 com resultados do banco; resultado de último recurso é transparente, passa pelas exclusões duras, busca a foto só das linhas da página atual depois da ordenação e da paginação, e é persistido com expiração; hit fechado que casa com linha aberta existente marca a linha como fechada e some da resposta; hit fechado novo não é persistido; o casamento com a base própria ignora linha cujo `google_place_id` ou vínculo Google já aponta para outro id e ignora linha não publicada (`PENDING_REVIEW` ou outra visibilidade oculta; visibilidade nula conta como publicada); entre várias linhas publicadas com o mesmo nome a até 50 m fica a mais próxima e, em empate, o menor id; o upsert nunca troca um `google_place_id` já gravado por outro diferente.
  - Prova: `./mvnw test -Dtest=GoogleFallbackServiceTest,TripadvisorScoreAdapterTest,PlacesApiClientTimeoutTest,GooglePlacesAdapterMockTest,GooglePlacesAdapterTest,DiscoverPlacesServiceTest,PlacePersistServiceTest,DiscoverHttpPostgresTest,NearbyV2FallbackHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest,NearbyV2MigratedSchemaTest`
- [x] C10: Quota por destino em tabela: Gramado/Canela 150/dia, pico 2,5×–3× (375–450), consumo atômico; destino sem quota não chama o Google.
  - Prova: `./mvnw test -Dtest=DestinationQuotaCalculatorTest,DestinationQuotaConcurrencyTest,DiscoverPlacesServiceTest`
- [x] C11: Curador exige login (401/403); curadores nascem pelo endpoint de admin, sem seed; papel CURATOR sem linha ativa em `registration.curator` recebe 403; curadoria registrada em `place_curation`; curador pode corrigir o mapeamento Tripadvisor.
  - Prova: `./mvnw test -Dtest=CuratorPlaceControllerTest,CurationServiceTest,CuratorPlaceJwtAuthenticationTest,AdminCuratorControllerTest,V2SchemaMigrationTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest,NearbyV2MigratedSchemaTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=TripadvisorMappingIT`
- [x] C12: Raio padrão da V2 = 10 km; buffer de 3 km no polígono do destino; a V1 mantém 5 km e sua paginação. O backfill V35 usa o mesmo polígono + 3 km de `DestinationResolver`.
  - Prova: `./mvnw test -Dtest=V1NearbyContractTest,DestinationResolverTest,DestinationPolygonBackfillMigrationTest,DiscoverPlacesServiceTest,GetNearbyPlacesServiceTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest`
- [x] C13: `/recommendations` só devolve patrocinados com a flag desligada; com a flag ligada, completa com `local_score > 0,8` rotulado `VOY_RECOMMENDED`; orgânicos ficam em `/discover`.
  - Prova: `./mvnw test -Dtest=RecommendationSeedPolicyTest,SponsoredOnlyRecommendationTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest,NearbyV2SeedHttpPostgresTest,NearbyV2MigratedSchemaTest`
- [x] C14: Selo de cobertura (`coverage_verified_at`) com uma fonte aberta ingerida com sucesso; destino vazio não carimba; fallback/seed exigem o selo; nenhum código de produção de `domain` referencia Gramado/Canela.
  - Prova: `./mvnw test -Dtest=CoverageReportServiceTest,GoogleFallbackServiceTest,RecommendationSeedPolicyTest,LocalScoreRecomputeJobTest,DomainLaunchAreaNamingTest,NearbyV2MigratedSchemaTest,DiscoverHttpPostgresTest,NearbyV2IngestHttpPostgresTest,NearbyV2AdminHttpPostgresTest,NearbyV2V1HttpPostgresTest,DiscoverSnapshotCapHttpPostgresTest,CoverageSealOneSourcePostgresTest`
- [x] C15: `./mvnw test -Dtest=ArchitectureFitnessTest` e `ApiDocumentationValidatorTest` verdes; OpenAPI documenta os endpoints novos.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,DiscoverPlacesControllerTest,OpenApiDocsSmokeTest`
- [x] C16: Os 8 jobs de lote disparam por `@Scheduled` atrás de `voy.jobs.enabled` / `VOY_JOBS_ENABLED`, default desligado, ligado só em produção, com crons configuráveis. `TouristHotspotDerivationJob` roda depois da ingestão OSM e antes do `LocalScoreRecomputeJob`.
  - Prova: `./mvnw test -Dtest=JobsSchedulingEnabledTest,JobsSchedulingDisabledTest,JobsSchedulingCronOverrideTest`

## Lean-checks do plano

- Criteria 1–16 têm C1–C16.
- As cinco decisões de 21/12/2026 estão no Problem, Flow, Impact, Criteria e Fase 7.
- Não há lista "Pending owner decisions" para Tripadvisor, hotspots, dumps, cobertura ou `is_chain`.
- Landing cita V36, V37, V42, adapters nativos, job de zonas e o endpoint de correção Tripadvisor.
- Round 8: Terra `X-API-Key`, contexto Google V2 2s/3s/0 retries, orçamento 5 s, foto da primeira página, upsert fill-in, pool Google de 8 threads, revalidação do flag fechado e mock adapter.
- Round 9: foto só das linhas da página atual, LocalScore limpo sem sinais, revalidação reabre, arredondamento só no score normalizado.
- Round 10: status fechado desconhecido não reabre; fallback fecha linha existente e não persiste hit fechado novo.
- Round 11: casamento próprio ignora Google id diferente (coluna ou vínculo), escolhe a linha mais próxima e, em empate, o menor id; o upsert não troca um Google id já gravado.
- Round 12: casamento próprio ignora linha não publicada (`PENDING_REVIEW`; visibilidade nula conta como publicada) e carrega vínculos Google em lote.

## Handoff

- Plano: specs/67-v2-nearby-local-first/plan.md
- Landing: migrations V26–V42; `Place` e modelos JPA; portas e repositórios novos; `DiscoverPlacesService`, `GoogleFallbackService`, `GoogleRevalidationService`, `LocalScoreCalculator`, `HardExclusionPolicy`, `LocalRelevanceComparator`, `EntityResolutionService`, `OpenDataIngestionService`, `CurationService`, `RecommendationSeedPolicy`, `CoverageReportService`, `TouristHotspotDerivationService`, `TripadvisorMappingService`; adapters OSM/FSQ OS/Cadastur; `TripadvisorApiClient` Terra; `GooglePlacesAdapterMock`; controllers `PlaceController` (`/discover`), `CuratorPlaceController`, `PlaceDedupAdminController`; 8 jobs `@Scheduled` atrás de `VOY_JOBS_ENABLED`
- Fora de escopo: dados first-party (saves, check-ins, avaliações próprias), sinais `localShare`/`saves` ativos, mudança do contrato V1 em produção (raio 5 km e paginação), app mobile, UI de curadoria, patrocínio dentro de `/discover`, Gate 2 E2E, revisão jurídica dos termos do Google, lista manual ou seed de `tourist_hotspot`
- Verificador: `/speckit.verify` numa sessão que não implementou este código
