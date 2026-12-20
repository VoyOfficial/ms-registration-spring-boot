# Checks — V2 lugares próximos, base própria primeiro

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: V26–V35 aplicam sobre V25 sem erro; a contagem de linhas de `place` é a mesma antes e depois; toda linha V1 tem `origin = 'GOOGLE'`; nada é apagado.
  - Prova: `./mvnw test -Dtest=V2SchemaMigrationTest,PlaceModelTest,AuthAcceptance`
- [ ] C2: `place_source_link` é única por (source, external_id); IDs do Google existentes viram vínculos; Tripadvisor guarda só o Location ID quando o ID já é conhecido. A origem do Location ID no fallback Google ao vivo continua pendente de decisão do dono.
  - Prova: `./mvnw test -Dtest=PlaceSourceLinkMigrationTest,NearbyV2HttpPostgresTest`
- [ ] C3: `is_local` é campo dedicado em `place`; só vira `true` por prova de curador (first-party fora do MVP).
  - Prova: `./mvnw test -Dtest=CurationServiceTest,OpenDataIngestionServiceTest,IsLocalProvenanceTest,NearbyV2MigratedSchemaTest`
- [ ] C4: OSM, FSQ OS e Cadastur viram linhas reais em `place` (nome, lat/lon, category, origem); nenhum job de lote chama Google, Tripadvisor ou Foursquare pago; ingestão idempotente; jobs leem extratos por URI configurável. O formato e os arquivos reais dos dumps continuam pendentes de decisão do dono.
  - Prova: `./mvnw test -Dtest=NearbyV2OpenDataIngestPostgresTest,OpenDataIngestionBoundaryTest`
- [ ] C5: Dedup: score ≥ 0,85 funde; 0,65 ≤ score < 0,85 entra na fila e fica oculto da API pública; < 0,65 mantém separado; enriquecimento do Google nunca cria linha duplicada e preserva a origem.
  - Prova: `./mvnw test -Dtest=EntityResolutionFlowTest,EntityResolutionServiceTest,PlaceUpsertOriginTest,NearbyV2MigratedSchemaTest,NearbyV2HttpPostgresTest`
- [ ] C6: LocalScore usa os seis sinais com pesos 0,30/0,25/0,15/0,10/0,10/0,10; `localShare` e `saves` valem 0 no MVP; nenhum sinal persistido deriva de dado do Google/Tripadvisor. A origem de `is_chain` continua pendente de decisão do dono.
  - Prova: `./mvnw test -Dtest=LocalScoreCalculatorTest,LocalScoreRecomputeJobTest,NearbyV2MigratedSchemaTest`
- [ ] C7: Distância é filtro duro (raio real rechecado); ordem: locais por LocalScore → demais → "em observação" por hotspot/distância; exclusões duras valem em `/v1/places`, `/discover` e `/recommendations`. Os hotspots de lançamento continuam pendentes de decisão do dono; a prova usa hotspot de teste.
  - Prova: `./mvnw test -Dtest=HardExclusionPolicyTest,LocalRelevanceComparatorTest,HardExclusionListsTest,NearbyV2HttpPostgresTest`
- [ ] C8: TTL de 30 dias em todos os campos do Google; expirado continua sendo servido; `GoogleRevalidationJob` mensal atualiza sem apagar; linhas da base própria com coordenada 0,0 são geocodificadas por nome + cidade, sem descobrir lugar novo.
  - Prova: `./mvnw test -Dtest=GoogleRevalidationJobTest,GoogleRevalidationServiceTest,DiscoverPlacesServiceTest,PlacePersistServiceTest,NearbyV2MigratedSchemaTest,NearbyV2HttpPostgresTest`
- [ ] C9: Página incompleta dispara o Google (primeiro) e o Tripadvisor (só nota); falha/timeout/quota ⇒ 200 com resultados do banco; resultado de último recurso é transparente, passa pelas exclusões duras e é persistido com expiração. Sem Location ID conhecido o Tripadvisor não é chamado; a origem desse ID no fallback ao vivo continua pendente.
  - Prova: `./mvnw test -Dtest=GoogleFallbackServiceTest,TripadvisorScoreAdapterTest,DiscoverPlacesServiceTest,NearbyV2HttpPostgresTest`
- [ ] C10: Quota por destino em tabela: Gramado/Canela 150/dia, pico 2,5×–3× (375–450), consumo atômico; destino sem quota não chama o Google.
  - Prova: `./mvnw test -Dtest=DestinationQuotaCalculatorTest,DestinationQuotaConcurrencyTest,DiscoverPlacesServiceTest`
- [ ] C11: Curador exige login (401/403); curadores nascem pelo endpoint de admin, sem seed; papel CURATOR sem linha ativa em `registration.curator` recebe 403; curadoria registrada em `place_curation`.
  - Prova: `./mvnw test -Dtest=CuratorPlaceControllerTest,CurationServiceTest,CuratorPlaceJwtAuthenticationTest,NearbyV2HttpPostgresTest`
- [ ] C12: Raio padrão da V2 = 10 km; buffer de 3 km no polígono do destino; a V1 mantém 5 km e sua paginação. O backfill V35 usa o mesmo polígono + 3 km de `DestinationResolver`.
  - Prova: `./mvnw test -Dtest=V1NearbyContractTest,DestinationResolverTest,DestinationPolygonBackfillMigrationTest,DiscoverPlacesServiceTest,GetNearbyPlacesServiceTest,NearbyV2HttpPostgresTest`
- [ ] C13: `/recommendations` só devolve patrocinados com a flag desligada; com a flag ligada, completa com `local_score > 0,8` rotulado `VOY_RECOMMENDED`; orgânicos ficam em `/discover`.
  - Prova: `./mvnw test -Dtest=RecommendationSeedPolicyTest,SponsoredOnlyRecommendationTest,NearbyV2HttpPostgresTest,NearbyV2SeedHttpPostgresTest,NearbyV2MigratedSchemaTest`
- [ ] C14: Amostra de cobertura registrada (`coverage_verified_at`) antes de habilitar fallback/seed em cada destino; destino vazio não carimba cobertura; nenhum código de produção de `domain` referencia Gramado/Canela. Se a cobertura exige as três fontes continua pendente de decisão do dono.
  - Prova: `./mvnw test -Dtest=CoverageReportServiceTest,LocalScoreRecomputeJobTest,DomainLaunchAreaNamingTest,NearbyV2MigratedSchemaTest,NearbyV2HttpPostgresTest`
- [ ] C15: `./mvnw test -Dtest=ArchitectureFitnessTest` e `ApiDocumentationValidatorTest` verdes; OpenAPI documenta os endpoints novos.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,DiscoverPlacesControllerTest,OpenApiDocsSmokeTest`
- [ ] C16: Os 7 jobs de lote disparam por `@Scheduled` atrás de `voy.jobs.enabled` / `VOY_JOBS_ENABLED`, default desligado, ligado só em produção, com crons configuráveis.
  - Prova: `./mvnw test -Dtest=JobsSchedulingEnabledTest,JobsSchedulingDisabledTest,JobsSchedulingCronOverrideTest`

## Pending owner decisions

- Origem do Tripadvisor Location ID no fallback Google ao vivo
- Dados de hotspot turístico de lançamento
- Formato e arquivos reais dos dumps OSM / FSQ OS / Cadastur
- Se a cobertura exige as três fontes
- Como `is_chain` é preenchido

## Handoff

- Plano: specs/67-v2-nearby-local-first/plan.md
- Landing: migrations V26–V35; `Place` e modelos JPA; portas e repositórios novos; `DiscoverPlacesService`, `GoogleFallbackService`, `GoogleRevalidationService`, `LocalScoreCalculator`, `HardExclusionPolicy`, `LocalRelevanceComparator`, `EntityResolutionService`, `OpenDataIngestionService`, `CurationService`, `RecommendationSeedPolicy`, `CoverageReportService`; controllers `PlaceController` (`/discover`), `CuratorPlaceController`, `PlaceDedupAdminController`; 7 jobs `@Scheduled` atrás de `VOY_JOBS_ENABLED`
- Fora de escopo: dados first-party (saves, check-ins, avaliações próprias), sinais `localShare`/`saves` ativos, mudança do contrato V1 em produção (raio 5 km e paginação), app mobile, UI de curadoria, patrocínio dentro de `/discover`, Gate 2 E2E, revisão jurídica dos termos do Google
- Verificador: `/speckit.verify` numa sessão que não implementou este código
