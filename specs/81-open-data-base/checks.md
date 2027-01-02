# Checks — Base própria vazia (Issue #81)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: Com URI OSM vazia e `live-enabled=true`, o pipeline persiste lugares `origin=OSM` no polígono + 3 km, com Overpass no bbox de cada destino. `syncAll` live não dispara `readAll()` nacional. Discover no ponto de Gramado do QA deixa de ser 100% `GOOGLE` depois de ingestão bem-sucedida. A segunda corrida é idempotente. Consulta live não usa bbox mundial e cada tile fica limitado.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataLiveOsmPostgresIT,OpenDataSaoPauloTilesPostgresIT,OpenDataTileCapPartialPostgresIT` falha se o stub receber `-90,-180,90,180` ou consulta sem bbox, se o bbox denso de São Paulo (250 elementos por tile) não persistir OSM no centro, ou se o teto descartar tiles já lidos; `./mvnw test -Dtest=OverpassOpenDataClientTest` (`saoPauloBboxFitsDefaultTileCap` falha se o default não cobrir 30 tiles; `denseSaoPauloTilesContinuePastElementCap` falha se a busca parar antes dos 30 tiles; `hugeBboxStopsAtTileCap` falha se o bbox enorme emitir mais tiles que o teto ou descartar o payload já baixado)

- [x] C2: Coordenada fora de qualquer destino provisiona município OSM (`admin_level=8`) automaticamente, com quota default, sem seed e sem curador. Criar destino novo no discover exige `X-User-Token` de usuário; o token compartilhado da API sozinho não cria. A request de discover não espera o Overpass. Teto global `voy.opendata.destination-create-daily-max` (default 20) impede destinos `osm-*` novos além do período de 24 h. Falha ou timeout do OSM não cria destino e não derruba o discover. Catch-up conta cada lookup Overpass, inclusive falha, até 20. Anel municipal com ways fora de ordem e invertidos fecha e contém o ponto de São Paulo; a segunda discover não consulta o limite de novo.
  - Prova: `./mvnw test -Dtest=DestinationProvisionServiceTest,OsmAdminBoundaryAdapterTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DestinationProvisionPostgresIT,DestinationProvisionCapPostgresIT` (`DestinationProvisionPostgresIT` falha se discover sem login criar destino ou chamar Overpass, ou se a request autenticada esperar o lookup municipal; `DestinationProvisionCapPostgresIT` falha se o teto diário ainda criar `osm-298285`; `OsmAdminBoundaryAdapterTest` falha se o anel gravado for o retângulo de bounds)

- [x] C3: FSQ OS sem URI não baixa Parquet nacional e não quebra o job. Cadastur sem URI não baixa o dump do Ministério, não geocodifica e não quebra o job. Com URI de extrato com coordenada, o adapter de arquivo grava `FSQ_OS` / `CADASTUR`. OSM live com taxa > 0 carimba cobertura.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataFileUriOffPostgresIT,OpenDataLiveOsmPostgresIT && ./mvnw test -Dtest=NearbyV2OpenDataIngestPostgresTest`

- [x] C4: Arquivo com URI preenchida continua no adapter atual. Payload acima de `max-bytes` falha só aquela fonte.
  - Prova: `./mvnw test -Dtest=NearbyV2OpenDataIngestPostgresTest,FileOpenDataAdapterMaxBytesTest,FileOpenDataAdapterHostTest`

- [x] C5: Catch-up com jobs on e pipeline sem sucesso em 20 h dispara depois do health UP. Sucesso fresco não redispara. Jobs off não dispara mesmo com catch-up ligado. `GoogleRevalidationJob` fica fora do catch-up diário. Yaml de teste desliga catch-up e live. Lock órfão ainda válido após restart não bloqueia o catch-up.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=JobCatchUpPostgresIT,JobCatchUpFreshPostgresIT,JobCatchUpJobsOffPostgresIT,JobCatchUpOrphanLockPostgresIT,JobCatchUpStartupRacePostgresIT && ./mvnw test -Dtest=JobsSchedulingEnabledTest,JobsSchedulingDisabledTest` (`JobCatchUpStartupRacePostgresIT` falha se a corrida `RUNNING` virar `FAILED` enquanto o pipeline ainda executa; `JobCatchUpFreshPostgresIT` e `JobCatchUpJobsOffPostgresIT` esperam a mesma janela de 10 s)

- [x] C6: `POST /v1/admin/jobs/{jobName}/run` exige admin (401/403), devolve 202, 404 para nome inválido, 409 se já há `RUNNING` com lock válido. Funciona com `voy.jobs.enabled=false`. `GET /v1/admin/jobs` mostra a última corrida. `GET /v1/admin/jobs/runs/{runId}` devolve 200 ou 404.
  - Prova: `./mvnw test -Dtest=AdminJobControllerTest,JobTriggerServiceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=JobRunPostgresIT` (`JobRunPostgresIT` afirma 409 com lock válido + `RUNNING` e o corpo de `GET /v1/admin/jobs` com `runId`, `jobName`, `trigger`, `status`, `startedAt`)

- [x] C7: Toda execução (cron, catch-up, admin) grava `job_run` no Postgres. Novo contexto Spring no mesmo banco ainda lê a última corrida via GET. `RUNNING` com lock expirado vira `FAILED` e não prende o 409. Falha parcial de destino aparece em `error_message` mesmo com `SUCCEEDED`.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=JobRunPostgresIT,JobRunRestartPostgresIT,JobPipelinePartialErrorPostgresIT,OpenDataTileCapPartialPostgresIT && ./mvnw test -Dtest=JobPipelineServiceTest` (`JobPipelinePartialErrorPostgresIT` falha se o pipeline `SUCCEEDED` perder o `error_message` da falha parcial; `OpenDataTileCapPartialPostgresIT` falha se o teto de tiles não gravar `open data tile cap exceeded` depois de persistir os tiles lidos)

- [x] C8: Health `openData` expõe `jobsEnabled`, modo das fontes e contagem OSM > 0, sem segredo. Status do health continua UP. Log de subida denuncia fonte `OFF` e pipeline atrasado.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataHealthPostgresIT` (falha se o log de subida não tiver `OPEN DATA STARTUP - pipeline stale` e a linha de estado configurado)

- [x] C9: README, `render.yaml` e `docs/remote-deploy.md` listam `VOY_OPENDATA_*`, live OSM, `VOY_OPENDATA_MAX_TILES`, `VOY_OPENDATA_DESTINATION_CREATE_DAILY_MAX`, catch-up e `VOY_JOBS_ENABLED`. README diz que Cadastur/FSQ precisam de URI de extrato com coordenada e que discover sem `X-User-Token` não cria destino. O trabalho não altera o serviço Render ao vivo.
  - Prova: inspeção de `README.md`, `render.yaml` e `docs/remote-deploy.md`

- [x] C10: Nenhuma migration V1–V46 é editada. Schema novo só em `V47__job_run.sql` e `V48__destination_created_at.sql` (renumerar no merge se outra irmã tomar esses números). Sem segredo na migration.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` lista só `V47__job_run.sql` e `V48__destination_created_at.sql`; inspeção do SQL sem senha, token ou URI com credencial

- [x] C11: Ranking local-first (#80) e nearby (#82) ficam intactos: `LocalRelevanceComparator`, `GetNearbyPlacesService` e `nearby-enabled` fora do diff. `DiscoverPlacesService` só ganha o `ensure`.
  - Prova: `git diff origin/develop...HEAD -- src/main/java/br/voy/domain/service/LocalRelevanceComparator.java src/main/java/br/voy/domain/service/GetNearbyPlacesService.java` vazio; `git diff origin/develop...HEAD -- src/main/resources/application.yaml` não altera `nearby-enabled`; inspeção de `DiscoverPlacesService`

- [x] C12: ITs da issue contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham ingestão, provisionamento, `job_run` nem health.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataLiveOsmPostgresIT,OpenDataSaoPauloTilesPostgresIT,OpenDataTileCapPartialPostgresIT,DestinationProvisionPostgresIT,DestinationProvisionCapPostgresIT,JobRunPostgresIT,JobRunRestartPostgresIT,JobCatchUpPostgresIT,JobCatchUpFreshPostgresIT,JobCatchUpJobsOffPostgresIT,JobCatchUpOrphanLockPostgresIT,JobCatchUpStartupRacePostgresIT,JobPipelinePartialErrorPostgresIT,OpenDataHealthPostgresIT,OpenDataFileUriOffPostgresIT`

- [x] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas. `domain` não importa `infrastructure.job`.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000; `./mvnw test -Dtest=ArchitectureFitnessTest`

- [x] C14: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e OpenAPI dos endpoints novos verdes.
  - Prova: `./mvnw clean verify && ./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,OpenApiDocsSmokeTest`

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões A–O estão em `plan.md` (Decisões acordadas) e o Criteria assume esses valores.
- Overlap #80/#82/#83 está no Impact; C11 trava o diff de ranking e nearby.
- Checklist de infra do Marlon não vira check de código.
- Cadastur oficial sem coordenada e URL default 404 ficaram fora do live; C3 trava URI vazia sem download.
- Live OSM por bbox (não `readAll` nacional) está em C1.
- Lock expirado / `RUNNING` órfão está em C7.
- Lean-checks independente em 01/01/2027: ingestão tile a tile, `max-tiles` 48, São Paulo denso, erro parcial do teto e `fetchPlaces` ausente batem com o código em `10342fd`.
- Lean-checks independente em 02/01/2027: JWT no discover, lookup no `taskExecutor`, teto diário 20 / 24 h, V48 `created_at`, `DestinationProvisionPostgresIT` e `DestinationProvisionCapPostgresIT` batem com o código em `6d30b937`. `tasks.md` e o Landing passam a citar V48, o teto e as duas ITs.

## Handoff

- Plano: specs/81-open-data-base/plan.md
- Landing: `DestinationProvisionService` (JWT, `taskExecutor`, teto diário), ingestão live OSM por bbox, `JobPipelineService` + `JobRunnerPort`, `AdminJobController`, `job_run` V47, `destination.created_at` V48, health `openData`, catch-up, README/`render.yaml`
- Fora de escopo: ranking #80, nearby #82, first-party, seed de destino/hotspot/curador, Parquet nacional FSQ, dump oficial Cadastur / geocode / XLSX, mudança ao vivo no Render, PR/merge/comentário GitHub
- Verificador: `/speckit.verify` numa sessão que não implementou este código
