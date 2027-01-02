# Base própria vazia: ingestão aberta, destinos automáticos e jobs verificáveis (Issue #81)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #81 (QA 31/12/2026, produção Render, `develop` @ `6fcf079`) + spec `specs/67-v2-nearby-local-first/` + decisões da #67 (`7654957975`, C4 `7894774872`, 21/12 `7912476936` / `7912608991` / `7912609407` / `7912610275` / `7912610676`) + login #72, rate limit #73, senha forte #75.
> Branch: `fix/81-open-data-base`. Slug: `specs/81-open-data-base/plan.md`.
> Feedforward: Work Item `ISSUE-81` existe. Sessão de lean-plan: `2026-12-31-issue-81-open-data-base-lean-plan`. Parent: `ISSUE-67` (V2 nearby local-first, work item ainda `in-progress` no vault). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs do mesmo QA (#80–#99) correm em paralelo. Este plano **não** altera ranking local-first (#80) nem o contrato/flag do nearby (#82).
> Lean-checks independente em 31/12/2026 fechou lacunas reais do plano (Cadastur oficial sem coordenada, `syncAll`/`readAll`, lock após hibernação, porta de jobs). Sem código de produção neste passo.
> Lean-checks independente em 01/01/2027 conferiu o código em `10342fd` contra este plano: ingestão Overpass tile a tile, teto `voy.opendata.max-tiles` (default 48), persistência sem corte por elementos, erro parcial quando o bbox passa do teto, `fetchPlaces` ausente, ITs de São Paulo denso e do teto, V47 `job_run`/`job_lock`.
> Lean-checks independente em 02/01/2027 conferiu o código em `6d30b937` contra este plano: discover autenticado (`X-User-Token`) agenda o município no `taskExecutor`; sem login não cria destino nem chama Overpass; teto `voy.opendata.destination-create-daily-max` (default 20) em 24 h; V48 `destination.created_at`; ITs `DestinationProvisionPostgresIT` e `DestinationProvisionCapPostgresIT`.
> Marlon pediu execução autônoma: cada ponto em aberto tem opções, recomendação adotada e registro em **Decisões acordadas**.

## Problem

Quem sofre: o usuário do discover V2 e o time que precisa da regra local-first da #67. Em produção, `GET /v1/places/discover` em Gramado (`-29.3746`, `-50.8764`) devolveu **272/272** itens com `origin=GOOGLE`. Nenhum veio de OSM, Foursquare OS, Cadastur ou curador. `isLocal` e `inObservation` ficaram `false`. Sem base própria, o LocalScore não tem o que priorizar.

O que falha hoje, no código em `6fcf079`:

- `VOY_OPENDATA_OSM_URI`, `VOY_OPENDATA_FSQ_OS_URI`, `VOY_OPENDATA_CADASTUR_URI` e `VOY_OPENDATA_ALLOWED_HOSTS` estão vazios. `FileOpenDataAdapter.readBytes()` devolve payload vazio quando a URI falta, e o job registra `created 0` sem erro.
- `render.yaml` e a tabela de env do README **não listam** essas quatro variáveis nem deixam `VOY_JOBS_ENABLED` no blueprint. O README já lista `VOY_JOBS_ENABLED` e os crons.
- Os 8 jobs só disparam por `@Scheduled` (03:00–05:30). O plano free do Render hiberna depois de ~15 min sem tráfego. A inferência do QA (jobs noturnos não rodaram) **não foi confirmada no banco**; não existe registro de última execução.
- Não há endpoint nem comando seguro para disparar um job. Os beans existem com a flag desligada, mas só o cron chama `scheduled()`.
- `OpenDataIngestionService.syncAll()` lê cada fonte com `readAll()` e só então percorre `destinationRepository.findAll()`. A única linha de produção nasce na V31 (`gramado-canela`). São Paulo e Porto Alegre, também no QA, não têm destino: mesmo com extrato nacional, a ingestão não cria lugar fora do polígono seed. Um `readAll()` live nacional de OSM ou FSQ estoura 512 MB / 0,15 CPU.
- `RelationalDestinationRepository.save` grava o destino e **não** grava `destination_quota`. Destino novo sem quota continua sem fallback (#67) e sem selo útil. `CoverageReportService` chama o mesmo `save`; a quota já gravada não pode sumir.
- O dump oficial do Cadastur (`dados.turismo.gov.br`) **não traz latitude/longitude**. O CSV de meios de hospedagem usa `;`, Latin-1 e colunas `Município`/`UF`/`Nome Fantasia`. Os trimestres recentes saem em XLSX. A URL `https://dados.turismo.gov.br/dataset/cadastur/resource/cadastur.csv` responde **404**. O adapter atual exige `id`/`nome`/`latitude`/`longitude` e ignora linha sem coordenada: um CSV oficial geraria `created 0`.
- Health do Actuator não diz se a fonte aberta está configurada, se os jobs estão ligados, nem quando cada job rodou pela última vez.

Verdade desejada: a base própria passa a ter lugares OSM em **qualquer** município consultado, sem lista manual de destino, sem seed de hotspot e sem curador preenchendo pipeline. FSQ OS e Cadastur entram quando houver extrato com coordenada apontado pela URI (arquivo hospedado). Os jobs rodam no cron **e** no catch-up depois que o serviço acorda, **e** por disparo admin. Cada execução fica gravada. Health e log de subida mostram o estado. Ranking (#80) e nearby (#82) continuam nas irmãs.

## Flow

1. **Subida.** Depois do Flyway (V1–V48), `OpenDataStartupLogger` registra, sem URI completa e sem segredo: jobs on/off, modo de cada fonte (`FILE` / `LIVE` / `OFF`), `live-enabled`, se o último pipeline `SUCCEEDED` está fresco. Corrida `RUNNING` cujo `job_lock.locked_until` já passou vira `FAILED` (`stale after sleep`). Health continua **UP** (o path do Render não pode cair).
2. **Discover** `GET /api/registration/v1/places/discover?latitude&longitude` → `PlaceController` → `DiscoverPlacesUseCase` → `DiscoverPlacesService`. Antes de ler a base, `DestinationProvisionService.ensure(lat, lon)`:
   - se `DestinationResolver` já acha destino (polígono + buffer 3 km), segue;
   - destino novo só entra com `X-User-Token` de usuário. Sem login, o discover segue o contrato atual e **não** chama Overpass;
   - com login, a request **não** espera o Overpass: o lookup municipal (`admin_level=8`) e o `save` de `destination` + `destination_quota` (150 / 2.5, **sem** `destination_peak_period` copiado de Gramado, slug `osm-{relationId}`) rodam no `taskExecutor`;
   - teto global `voy.opendata.destination-create-daily-max` (default 20) conta destinos `osm-*` com `created_at` nas últimas 24 h; no teto, não cria;
   - timeout default 8 s, falha, ou polígono vazio: **não** cria destino; o discover segue o contrato atual (pode 204). Sem 5xx por OSM fora.
   - corrida concorrente no mesmo `osm-{relationId}`: o unique de `destination.slug` ganha; o perdedor relê a linha.
   - a request **não** espera ingestão Overpass de POI nem o lookup municipal.
3. **Catch-up.** Com `voy.jobs.enabled=true` e `voy.jobs.catch-up-enabled=true`, `ApplicationReadyEvent` agenda o pipeline se não houver `PIPELINE` `SUCCEEDED` nas últimas 20 h. Roda em thread daemon, **depois** do health UP. Ordem: provisionar destinos a partir de lugares com `destination_id` nulo (primeiro `DestinationResolver`; senão um lookup municipal por coordenada ainda descoberta, sequencial, com teto de 20 lookups novos por corrida; o teto diário de destinos `osm-*` também vale aqui, sem exigir JWT) → `OpenDataSyncJob` → `CadasturSyncJob` → `EntityResolutionJob` → `DestinationBackfillJob` → `TouristHotspotDerivationJob` → `LocalScoreRecomputeJob` → `CoverageReportJob`. `GoogleRevalidationJob` fica de fora do catch-up diário (cron mensal + disparo admin).
4. **Cron.** Os 8 `@Scheduled` atuais permanecem, atrás de `VOY_JOBS_ENABLED`. Cada `scheduled()` passa a gravar `job_run`. Lock impede sobrepor catch-up, cron e admin. `locked_until` default 45 min; ao expirar, a próxima corrida assume o lock.
5. **Ingestão.** URI de arquivo preenchida: adapter atual (classpath / path / HTTPS + allowlist). URI OSM vazia e `live-enabled=true`: **não** chama `readAll()` nacional. `syncAll` / `syncSource` pedem leitura por destino e o adapter consulta Overpass no bbox do destino (nós/ways com `name` e `tourism`/`amenity`/`shop`, `out center`), um destino por vez, teto `max-bytes`, timeout 25 s, User-Agent `voy.opendata.user-agent`. O bbox vira tiles de 0,12°; cada tile é consultado, parseado e persistido na hora. A corrida percorre todos os tiles até `voy.opendata.max-tiles` (default 48) sem corte por quantidade acumulada de elementos. São Paulo com buffer 3 km cabe em 30 tiles. Bbox acima do teto persiste os tiles já lidos e grava `error_message` `open data tile cap exceeded`. Falha de um destino não aborta os outros. FSQ OS **não** baixa o Parquet nacional e só ingere se `VOY_OPENDATA_FSQ_OS_URI` apontar para um extrato. Cadastur **não** baixa o dump do Ministério: URI vazia devolve lista vazia; URI preenchida segue o adapter atual (extrato com coordenada). Uma fonte aberta com taxa > 0 carimba `coverage_verified_at` (#67, 21/12). OSM live basta para o selo.
6. **Admin dispara.** `POST /v1/admin/jobs/pipeline/run` ou `POST /v1/admin/jobs/{jobName}/run` → 202 + `runId`. Sem `X-User-Token` → 401. Autenticado sem papel ADMIN → 403. `jobName` desconhecido → 404. Já existe `RUNNING` com lock válido → 409. A execução é assíncrona. `GET /v1/admin/jobs` lista a última corrida de cada job. `GET /v1/admin/jobs/runs/{runId}` detalha uma corrida.
7. **Health.** `GET /actuator/portal-admin/health` inclui o componente `openData`: origens publicadas (`OSM`, `FSQ_OS`, `CADASTUR`, `CURATOR`, `GOOGLE`), destinos, jobs enabled, último sucesso do pipeline, modo das fontes. Continua público, como hoje. Sem token, sem senha, sem URI com query string.
8. **Erro de fonte.** Download acima de `voy.opendata.max-bytes` (default 32 MiB), host fora da allowlist, timeout ou HTTP ≥ 400: aquela fonte falha, `job_run.status=FAILED` se o job inteiro não puder seguir; se só um destino OSM falhar, as outras destinos/fontes seguem e a corrida termina `SUCCEEDED` com `error_message` curto. Bbox acima de `max-tiles` também termina `SUCCEEDED` com `open data tile cap exceeded` depois de persistir os tiles lidos. Discover não quebra.

## Impact

**Muda**

- Discover autenticado agenda o provisionamento municipal OSM quando a coordenada ainda não cai em nenhum polígono. Sem login não cria destino. Teto diário global limita destinos novos.
- Ingestão OSM funciona sem arquivo hospedado, no modo live, por bbox de destino, tile a tile, com teto `max-tiles`.
- Pipeline de catch-up no wake, disparo admin, lock com expiração e tabela `job_run`.
- Health e log de subida passam a denunciar base vazia / fonte `OFF` / job atrasado.
- README, `render.yaml` e `docs/remote-deploy.md` documentam as env de dados abertos e jobs.
- `DestinationRepository.save` passa a persistir quota quando o domínio traz `dailyGoogleCalls`, e preserva quota já existente quando o save vem da cobertura.

**Não muda**

- Contrato V1 de `GET /v1/places` (raio 5 km, paginação, token). Flag `voy.places.v2.nearby-enabled` continua `false` (#82).
- Fórmula do LocalScore, `LocalRelevanceComparator`, filtro de tipo, rebaixamento de rede/zona (#80).
- Google como descoberta: continua último recurso, só com destino + cobertura + quota.
- TTL 30 dias, stale-while-revalidate, `is_chain` só na ingestão, hotspots só `OSM_DERIVED`, Tripadvisor só Location ID, first-party fora do MVP.
- Login, JWT, rate limit, política de senha, dedup admin, curadoria.
- Plano, instância e env **ao vivo** no Render: este trabalho não chama a API do Render.
- Migrations V1–V46. Sem seed novo de destino, hotspot, curador ou `is_chain`.
- Parser Cadastur/FSQ de arquivo com coordenada. Sem geocode do dump oficial e sem leitor XLSX neste passo.
- Construtores de teste de `DiscoverPlacesService` (`DiscoverPlacesServiceTest`, `HardExclusionListsTest`, `DiscoverSnapshotPostgresTest`) ganham o colaborador novo; o contrato HTTP do discover não muda.

**Sobreposição com irmãs**

| Issue | Relação | Arquivo compartilhado | Regra |
| --- | --- | --- | --- |
| #80 local-first | Precisa da base própria; não corrige ingestão | `DiscoverPlacesService` | #81 só insere `ensure` no início. Não mexe em ordem, score, tipo, `isLocal`. Quem mergear depois rebaseia. |
| #82 nearby | Nearby ainda ordena por distância | `GetNearbyPlacesService`, `application.yaml` (`nearby-enabled`) | #81 **não** edita esses dois. Nearby ganha destino novo só depois que alguém consultou discover ou o catch-up viu lugar sem `destination_id`. |
| #83 login admin | Disparo admin exige admin autenticado | nenhum de login | Catch-up e cron **não** dependem do login. Checklist: se #83 ainda falhar, usar catch-up/cron, não o POST admin. |
| #88 / #89 | 401 vs 422 em rota admin | `ExceptionHandlerAdvice` | Endpoints novos reusam 401/403/404/409 já mapeados. Não reordenar validação. |
| #90 recomendações SP | 404 de patrocínio | nenhum | Fora de escopo. |
| #95 duplicata discover | Dedup | `EntityResolutionJob` só é **chamado** | Limiares 0,85 / 0,65 intactos. |

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `OpenDataSyncJob`, `CadasturSyncJob`, `EntityResolutionJob`, `DestinationBackfillJob`, `TouristHotspotDerivationJob`, `LocalScoreRecomputeJob`, `CoverageReportJob`, `GoogleRevalidationJob` | **Reuso** — `run()` já existe; `scheduled()` passa a registrar `job_run` |
| `OpenDataIngestionService`, adapters OSM/FSQ/Cadastur, `FileOpenDataAdapter` | **Editar** — live OSM via `readWithin`; teto de bytes; `syncAll` live não usa `readAll()` nacional |
| `DestinationResolver`, `DestinationAssignment`, `CoverageReportService`, `LocalScoreCalculator` | **Reuso** |
| `DestinationRepository` / `RelationalDestinationRepository` | **Editar** — `save` persiste quota e não apaga quota no save de cobertura |
| `PlaceDedupResolveService` (ADMIN + `CurrentUserPort`) | **Reuso de padrão** no disparo admin |
| `JobsSchedulingConfig` | **Reuso** — cron continua atrás da flag |
| `DiscoverPlacesService` | **Editar só** a chamada `ensure` (overlap #80) |
| `DestinationProvisionService` | **Criar** em `domain` |
| `OsmAdminBoundaryPort`, `JobRunnerPort`, `JobLockPort` | **Criar** em `domain.ports` |
| `JobRunRepository` | **Criar** |
| `JobPipelineService`, `JobTriggerUseCase` / `JobTriggerService` | **Criar** em `domain`; pipeline chama `JobRunnerPort`, nunca classe `*Job` de infrastructure (`ArchitectureFitnessTest`) |
| `AdminJobController` | **Criar** |
| `JobRunnerAdapter` | **Criar** em infrastructure; delega aos 8 jobs |
| `OpenDataHealthIndicator`, `OpenDataStartupLogger`, `JobCatchUpListener` | **Criar** em `infrastructure` |
| Overpass de POI por bbox e de limite municipal `admin_level=8` | **Criar** adapter; testes usam fixture/stub HTTP local, sem rede no `verify` |
| `CadasturLiveClient` / dump oficial do Ministério | **Não criar** |
| FSQ Parquet nacional ao vivo | **Não criar** |
| Geocode Nominatim do Cadastur, parser XLSX | **Não criar** neste código |
| Fila Redis, cron Render, keep-alive pago | **Não criar** neste código |

Busca de reuso: não há `JobRun`, disparo admin de job, health de dados abertos, nem criação automática de `destination`. Os samples `classpath:opendata/*-sample.json` de teste **não** são fonte de produção. `src/test/resources/application.yaml` já aponta URI classpath de sample; o yaml de teste **mantém** essas URI e só acrescenta `live-enabled: false` e `catch-up-enabled: false`.

## Surface

Contexto: `/api/registration`.

**`GET /v1/places/discover`**

Contrato HTTP igual (200 / 204 / 400 / 422 de token). Efeito novo: coordenada sem destino, com `X-User-Token`, agenda o município; a request não espera Overpass. Sem login não cria destino. A primeira resposta ainda pode vir só com Google ou 204 até o pipeline ingerir e carimbar cobertura. Pedido seguinte, com base OSM publicada, passa a devolver `origin=OSM`. FSQ OS e Cadastur só aparecem se a URI de extrato com coordenada estiver preenchida.

**`POST /v1/admin/jobs/{jobName}/run`**

`jobName`: `open-data-sync` \| `cadastur-sync` \| `entity-resolution` \| `destination-backfill` \| `tourist-hotspot` \| `local-score` \| `coverage-report` \| `google-revalidation` \| `pipeline`.

| Status | Quando |
| --- | --- |
| 202 | Aceito. Corpo `{ "runId", "jobName", "status": "RUNNING" }` |
| 401 | Sem usuário (`error.auth.unauthenticated`) |
| 403 | Sem papel ADMIN (`error.auth.forbidden`) |
| 404 | `jobName` desconhecido (`job.unknown`) |
| 409 | Já há execução `RUNNING` com lock válido (`job.already.running`) |

**`GET /v1/admin/jobs`**

200 com a última corrida de cada job (`jobName`, `trigger`, `status`, `startedAt`, `finishedAt`, `createdCount`, `errorMessage` curto). 401 / 403 iguais.

**`GET /v1/admin/jobs/runs/{runId}`**

200, 401, 403, 404 (`job.run.missing`).

Auth: `Authorization: Bearer` (`API_ACCESS_TOKEN` se `REQUIRE_API_TOKEN=true`) + `X-User-Token` JWT. Papel lido do banco, como no dedup.

**Health** (já público): `GET /actuator/portal-admin/health` ganha `components.openData.details` com contagens e flags. Status agregado permanece UP se o banco estiver UP.

i18n novo: `job.unknown`, `job.already.running`, `job.run.missing`.

Propriedades:

```yaml
voy:
  opendata:
    live-enabled: ${VOY_OPENDATA_LIVE_ENABLED:true}
    max-bytes: ${VOY_OPENDATA_MAX_BYTES:33554432}
    user-agent: ${VOY_OPENDATA_USER_AGENT:voy-ms-registration}
    overpass-url: ${VOY_OPENDATA_OVERPASS_URL:https://overpass-api.de/api/interpreter}
    overpass-timeout-ms: ${VOY_OPENDATA_OVERPASS_TIMEOUT_MS:25000}
    boundary-timeout-ms: ${VOY_OPENDATA_BOUNDARY_TIMEOUT_MS:8000}
    max-tiles: ${VOY_OPENDATA_MAX_TILES:48}
    destination-create-daily-max: ${VOY_OPENDATA_DESTINATION_CREATE_DAILY_MAX:20}
    allowed-hosts: ${VOY_OPENDATA_ALLOWED_HOSTS:}
    osm:
      uri: ${VOY_OPENDATA_OSM_URI:}
    fsq-os:
      uri: ${VOY_OPENDATA_FSQ_OS_URI:}
    cadastur:
      uri: ${VOY_OPENDATA_CADASTUR_URI:}
  jobs:
    enabled: ${VOY_JOBS_ENABLED:false}
    catch-up-enabled: ${VOY_JOBS_CATCH_UP_ENABLED:true}
    catch-up-max-age: ${VOY_JOBS_CATCH_UP_MAX_AGE:20h}
    lock-ttl: ${VOY_JOBS_LOCK_TTL:45m}
    catch-up-provision-limit: ${VOY_JOBS_CATCH_UP_PROVISION_LIMIT:20}
```

Allowlist efetiva no modo live OSM = `VOY_OPENDATA_ALLOWED_HOSTS` ∪ host de `overpass-url` (`overpass-api.de` no default). Arquivo HTTPS continua exigindo allowlist explícita, como na #67. Sem URL live de Cadastur. Sem segredo novo. `JWT_HMAC_SECRET` e tokens seguem env.

`src/test/resources/application.yaml`: manter as URI `classpath:opendata/*-sample.json`; acrescentar `live-enabled: false` e `catch-up-enabled: false`, para o `verify` não falar com a internet e para `JobsSchedulingEnabledTest` (`voy.jobs.enabled=true`) não disparar pipeline no `@SpringBootTest`. ITs de live ligam `live-enabled` e apontam `overpass-url` para stub local.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo de plano.

**domain**

- `service/DestinationProvisionService.java` — resolve destino existente; destino novo no discover só com `CurrentUserPort`; lookup OSM e `save` no `taskExecutor`; teto diário `osm-*`; catch-up chama `provisionMissing` sem JWT
- `service/JobPipelineService.java` — ordem do pipeline, lock, registro; depende de `JobRunnerPort`
- `usecase/JobTriggerUseCase.java` + `service/JobTriggerService.java` — ADMIN, 202/409
- `ports/OsmAdminBoundaryPort.java`
- `ports/JobLockPort.java`
- `ports/JobRunnerPort.java`
- `ports/OpenDataSourcePort.java` — `readsPerDestination` e `readWithinBatches`
- `repository/JobRunRepository.java`
- `repository/DestinationRepository.java` — `save` com quota; `countProvisionedSince` para o teto diário `osm-*`
- `entity/JobRun.java`, `entity/JobName.java`, `entity/JobTrigger.java`, `entity/JobRunStatus.java`
- `entity/GeoPolygon.java` — `ring()` para o bbox
- `entity/MunicipalBoundary.java`
- `exception/JobUnknownException.java`, `JobAlreadyRunningException.java`, `JobRunMissingException.java`
- `service/OpenDataIngestionService.java` — live OSM por lote de tile; destino novo entra no `findAll`; falha de um destino não aborta os outros; teto de tiles grava erro parcial
- `service/DiscoverPlacesService.java` — só `destinationProvisionService.ensure(...)` no início do discover

**application**

- `controller/AdminJobController.java` + `controller/response/JobRunResponse.java` (`@Schema` / `@Operation` para o validador OpenAPI)
- `controller/PlaceController.java` — intacto se o service já chama `ensure`
- `advice/ExceptionHandlerAdvice.java` — 404/409 dos jobs (cabe no teto de 1000)

**infrastructure**

- `ingestion/OsmExtractAdapter.java`, `FileOpenDataAdapter.java` — live por tile, teto, bbox; `readAll()` live OSM devolve vazio, nunca consulta o país
- `ingestion/FsqOsPlacesAdapter.java` — URI vazia continua lista vazia (não baixa Parquet nacional)
- `ingestion/CadasturAdapter.java` — URI vazia continua lista vazia (não baixa dump do Ministério)
- `ingestion/OverpassOpenDataClient.java` — tiles 0,12°, `max-tiles` default 48, persistência tile a tile
- `ingestion/OsmAdminBoundaryAdapter.java` — costura anel municipal; bounds só se o anel não fechar
- `job/OpenDataSyncJob.java`, `CadasturSyncJob.java`, `EntityResolutionJob.java`, `DestinationBackfillJob.java`, `TouristHotspotDerivationJob.java`, `LocalScoreRecomputeJob.java`, `CoverageReportJob.java`, `GoogleRevalidationJob.java` — `scheduled()` grava `job_run` via pipeline/recorder
- `job/JobRunnerAdapter.java`
- `job/JobScheduleRecorder.java`
- `job/JobStartupRecovery.java` — órfão `RUNNING` e lock na subida
- `job/JobCatchUpListener.java` — só com `voy.jobs.enabled=true` e `catch-up-enabled=true`
- `config/OpenDataStartupLogger.java`
- `config/OpenDataHealthIndicator.java`
- `model/DestinationModel.java` — `createdAt`
- `repository/jpa/DestinationJpaRepository.java` — `countBySlugStartingWithAndCreatedAtGreaterThanEqual`
- `repository/relational/RelationalDestinationRepository.java` — quota no save; preserva `created_at` no update; conta `osm-*` desde o instante pedido
- `repository/relational/JdbcJobRunAdapter.java`, `JdbcJobLockAdapter.java`
- `resources/application.yaml` — live OSM, `max-tiles`, `destination-create-daily-max`, catch-up
- `resources/messages.properties`
- `db/migration/V47__job_run.sql` — `registration.job_run` (`id`, `job_name`, `trigger`, `status`, `started_at`, `finished_at`, `created_count`, `error_message` varchar(500)) + `registration.job_lock` (`lock_name` PK, `locked_until`, `owner`). Sem segredo. Sem URI. Sem e-mail.
- `db/migration/V48__destination_created_at.sql` — `registration.destination.created_at` para o teto diário de destinos `osm-*`.

**docs / config de deploy (código, não dashboard)**

- `README.md` — quatro env de dados abertos, live OSM, max-bytes, max-tiles, `VOY_OPENDATA_DESTINATION_CREATE_DAILY_MAX`, catch-up, disparo admin; Cadastur/FSQ continuam exigindo URI de extrato com coordenada
- `render.yaml` — declara as env (valores vazios ou defaults; `VOY_JOBS_ENABLED=true` no blueprint de produção). Não aplica o blueprint.
- `docs/remote-deploy.md` — smoke: health `openData`, contagem de origem; lista `VOY_OPENDATA_MAX_TILES`, `VOY_OPENDATA_DESTINATION_CREATE_DAILY_MAX` e catch-up
- `docs/changes/2026-12-31-open-data-base.md`

**testes** (Postgres real + Flyway, `IT_DATASOURCE_*`, banco `voy_nearby_v2_it`; H2 e Mockito sozinhos não fecham)

- `DestinationProvisionServiceTest` — destino existente não duplica; fixture de limite cria slug `osm-{id}` + quota 150/2.5; sem usuário não consulta OSM; teto diário não cria linha; falha OSM não cria linha; catch-up conta lookup falho até 20
- `JobPipelineServiceTest` — ordem; lock; falha de um destino OSM não aborta os outros
- `JobTriggerServiceTest` — 401/403/404/409
- `AdminJobControllerTest` — MockMvc 202/401/403/404 e GET da corrida
- `OpenDataLiveOsmPostgresIT` — URI OSM vazia, live ligado, Overpass **stub HTTP local** (não a internet), stub recebe consulta de bbox do destino (não consulta nacional), destino fixture, discover Gramado-equivalente passa a ter `origin=OSM`; segunda corrida idempotente
- `OpenDataSaoPauloTilesPostgresIT` — bbox denso de São Paulo com 250 elementos por tile persiste OSM no centro depois de pelo menos 30 consultas
- `OpenDataTileCapPartialPostgresIT` — bbox acima do teto persiste os tiles lidos e grava `open data tile cap exceeded`
- `OverpassOpenDataClientTest` — São Paulo cabe em 30 tiles e no default 48; tiles densos seguem além de 2000 elementos; bbox enorme para no teto sem descartar o payload já baixado
- `DestinationProvisionPostgresIT` — discover sem login não cria destino nem chama Overpass; discover autenticado devolve antes do lookup municipal; coordenada de São Paulo cria município depois do job assíncrono; ingest stub grava OSM; `gramado-canela` da V31 permanece; falha do stub OSM não cria destino e discover não vira 5xx
- `DestinationProvisionCapPostgresIT` — com teto diário 1 e um `osm-*` já gravado, discover autenticado não cria `osm-298285` nem consulta o limite
- `OsmAdminBoundaryAdapterTest` — ways fora de ordem e invertidos fecham anel que contém São Paulo e não é o retângulo de bounds
- `JobRunPostgresIT` — cron (`scheduled()`) e POST admin gravam `SUCCEEDED`; 409 com lock válido; GET da última corrida
- `JobRunRestartPostgresIT` — restart do contexto no mesmo Postgres mantém a última corrida
- `JobPipelinePartialErrorPostgresIT` — falha parcial de destino deixa `SUCCEEDED` com `error_message`
- `OpenDataHealthPostgresIT` — health `openData` mostra jobs, modo da fonte e contagem OSM > 0 depois da ingestão stub; status agregado UP; corpo sem URI com credencial; log de subida cita fonte `OFF` / pipeline atrasado sem URI
- `OpenDataFileUriOffPostgresIT` — URI FSQ e Cadastur vazias: nenhum download, job não quebra, zero linha `FSQ_OS`/`CADASTUR` nova; OSM live stub ainda carimba cobertura
- `JobCatchUpPostgresIT` — jobs on, último sucesso ausente → pipeline roda depois do health UP; `GoogleRevalidationJob` não executa no catch-up
- `JobCatchUpFreshPostgresIT` / `JobCatchUpJobsOffPostgresIT` / `JobCatchUpOrphanLockPostgresIT` / `JobCatchUpStartupRacePostgresIT` — sucesso fresco e jobs off não disparam; lock órfão ainda válido não bloqueia; corrida viva não vira `FAILED` no meio
- `FileOpenDataAdapterMaxBytesTest` — payload acima do teto falha a fonte
- `FileOpenDataAdapterHostTest` — host fora da allowlist falha a fonte
- `OverpassStubServer.java` — stub HTTP local das ITs live
- `src/test/resources/application.yaml` — `live-enabled: false` e `catch-up-enabled: false`
- `AuthAcceptance.java` — última migration passa a ser V48
- `JobsSchedulingEnabledTest` / `DisabledTest` continuam verdes; beans dos 8 jobs seguem presentes com a flag off; disparo admin funciona com a flag off
- `NearbyV2OpenDataIngestPostgresTest` continua verde com URI classpath (modo arquivo)
- `DiscoverPlacesServiceTest`, `HardExclusionListsTest`, `DiscoverSnapshotPostgresTest` atualizados para o construtor novo e continuam verdes
- `ArchitectureFitnessTest`, `ApiDocumentationValidatorTest`, `OpenApiDocsSmokeTest`
- `./mvnw clean verify` verde

**fora do Landing**

- `LocalScoreCalculator`, `LocalRelevanceComparator`, `LocalPlaceSignals`, `HardExclusionPolicy`, `GetNearbyPlacesService`, `voy.places.v2.nearby-enabled`
- Qualquer migration V1–V46
- Seed de destino além da V31 já aplicada; lista manual de hotspot; coluna `is_admin`; seed de curador
- Download do Parquet nacional FSQ OS; download do dump oficial Cadastur; geocode; parser XLSX
- Chamada à API/dashboard do Render
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas

## Criteria

1. Com URI OSM vazia e `live-enabled=true`, o pipeline (catch-up, cron ou admin) persiste lugares `origin=OSM` dentro do polígono + 3 km, consultando Overpass no bbox de cada destino. `syncAll` live não dispara `readAll()` nacional. A consulta live não usa bbox mundial. Cada tile fica limitado; a ingestão persiste tile a tile e percorre todos os tiles até `voy.opendata.max-tiles` (default 48) sem corte por elementos acumulados. São Paulo denso (250 elementos por tile) grava OSM no centro. Discover no ponto de Gramado do QA deixa de ser 100% `GOOGLE` depois de uma ingestão bem-sucedida. A segunda corrida é idempotente.
2. Coordenada fora de qualquer destino (ex.: São Paulo do QA) provisiona município OSM (`admin_level=8`) automaticamente, com quota default, sem seed e sem ação de curador. Discover só agenda destino novo com usuário autenticado (`X-User-Token`); a request não espera Overpass. Teto global diário limita destinos `osm-*` novos. Falha ou timeout do OSM não cria destino e não derruba o discover. Catch-up conta cada lookup Overpass, inclusive falha, até 20. Anel municipal com ways fora de ordem e invertidos fecha e contém o ponto de São Paulo; a segunda discover não consulta o limite de novo.
3. FSQ OS sem URI não baixa Parquet nacional e não quebra o job. Cadastur sem URI não baixa o dump do Ministério, não geocodifica e não quebra o job. Com URI de extrato com coordenada, o adapter de arquivo atual continua gravando `FSQ_OS` / `CADASTUR`. Uma fonte aberta com taxa > 0 (OSM live basta) carimba cobertura.
4. Arquivo com URI preenchida continua no adapter atual (classpath/HTTPS + allowlist). Payload acima de `max-bytes` falha só aquela fonte.
5. Catch-up: `VOY_JOBS_ENABLED=true` e pipeline sem sucesso em 20 h dispara o pipeline depois do health UP. Sucesso fresco não redispara. Jobs off não dispara catch-up. `GoogleRevalidationJob` não entra no catch-up diário. `src/test/resources/application.yaml` desliga catch-up e live para o `verify` e para `JobsSchedulingEnabledTest`. Lock órfão ainda válido após restart não bloqueia o catch-up. Corrida `RUNNING` viva não vira `FAILED` no meio do pipeline.
6. `POST /v1/admin/jobs/{jobName}/run` exige admin (401/403), devolve 202, 404 para nome inválido, 409 se já há `RUNNING` com lock válido. Funciona com `voy.jobs.enabled=false`. `GET /v1/admin/jobs` mostra a última corrida. `GET /v1/admin/jobs/runs/{runId}` devolve 200 ou 404.
7. Toda execução (cron, catch-up, admin) grava `job_run` no Postgres. Novo contexto Spring no mesmo banco ainda lê a última corrida. `RUNNING` com lock expirado vira `FAILED` e não prende o 409 depois da hibernação. Falha parcial de destino e teto de tiles aparecem em `error_message` mesmo com `SUCCEEDED`.
8. Health `openData` expõe jobs enabled, modo das fontes e contagem por origem, sem segredo. Status do health continua UP para o probe do Render. Log de subida denuncia fonte `OFF` e pipeline atrasado, sem URI com credencial.
9. README, `render.yaml` e `docs/remote-deploy.md` listam `VOY_OPENDATA_*`, live OSM, `VOY_OPENDATA_MAX_TILES`, `VOY_OPENDATA_DESTINATION_CREATE_DAILY_MAX`, catch-up e `VOY_JOBS_ENABLED`. README deixa explícito que Cadastur/FSQ precisam de URI de extrato com coordenada e que discover sem `X-User-Token` não cria destino. Este trabalho não altera o serviço Render ao vivo.
10. Nenhuma migration V1–V46 é editada. Schema novo só em `V47__job_run.sql` e `V48__destination_created_at.sql` (renumerar no merge se outra irmã tomar esses números). Sem segredo na migration.
11. Ranking local-first (#80) e nearby (#82) ficam intactos: `LocalRelevanceComparator`, `GetNearbyPlacesService` e `nearby-enabled` fora do diff. `DiscoverPlacesService` só ganha o `ensure`.
12. ITs da issue contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham ingestão, provisionamento, `job_run` nem health.
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas. `domain` não importa `infrastructure.job`.
14. `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e OpenAPI dos endpoints novos verdes.

## Decisões acordadas

Marlon pediu plano autônomo. Cada item lista opções, a recomendação e o valor adotado. Criteria 1–14 assumem estes valores. O lean-checks de 31/12/2026 revisou A, C, E e L–O com evidência do código e do dump oficial.

### A. Fonte aberta sem arquivo hospedado

1. Só documentar URI de extrato regional de Gramado/Canela e pedir para o Marlon hospedar o arquivo.
2. URI de arquivo quando preenchida; URI OSM vazia + live: Overpass no bbox do destino. FSQ OS e Cadastur só com URI de extrato com coordenada.
3. Exigir as três URI de arquivo antes de qualquer ingestão.
4. Cadastur live no dump oficial do Ministério, filtro por bbox.

**Adotado: 2.** OSM Overpass já traz coordenada e escala para qualquer município. O selo da #67 aceita uma fonte; OSM live basta. A opção 4 cai: o dump oficial não tem lat/lon, o trimestre atual é XLSX, e `.../cadastur/resource/cadastur.csv` responde 404. Geocode nacional não cabe em 512 MB / 0,15 CPU. Allowlist de arquivo HTTPS permanece. Host de Overpass entra na allowlist efetiva.

### B. Destinos além de Gramado/Canela

1. Manter só o seed V31; outras cidades seguem só Google.
2. Endpoint admin para cadastrar destino (trabalho manual por lugar).
3. Provisionar município pelo limite administrativo OSM no discover e no catch-up (lugares com `destination_id` nulo), com quota default 150 / 2.5 e sem copiar picos de Gramado.

**Adotado: 3.** A V31 já rejeitou seed de curador; lista manual de destino tem o mesmo problema. Discover não espera a ingestão de POI. Falha OSM não cria destino. No Brasil o município é `admin_level=8`. Catch-up limita lookups novos para caber no free plan.

### C. Jobs versus hibernação do free

1. Confiar só no `@Scheduled` das 03:00–05:30.
2. Catch-up assíncrono no `ApplicationReadyEvent` quando o último `PIPELINE` `SUCCEEDED` tem mais de 20 h, **mais** o cron atual.
3. Só disparo manual.

**Adotado: 2.** O tráfego que acorda o serviço vira a janela do pipeline. Health sobe antes do catch-up. Plano pago / keep-alive fica no checklist de infra, fora deste código.

### D. Superfície de disparo

1. Comando CLI / `ApplicationRunner` com argumento.
2. HTTP admin `POST /v1/admin/jobs/{jobName}/run` (e `pipeline`) + `GET` da última corrida.
3. Trigger público sem login.

**Adotado: 2.** Mesmo padrão ADMIN do dedup. 202 assíncrono para não estourar timeout do Render. CLI no free plan não tem shell estável.

### E. Onde gravar a última execução

1. Memória da JVM (some no sleep).
2. Postgres `job_run` + `job_lock` em V47, com `locked_until`.
3. Só log.

**Adotado: 2.** Sobrevive a hibernação e restart, como os contadores da #73. Sem Redis. Lock expirado solta `RUNNING` órfão depois do sleep.

### F. Sinal de saúde

1. Indicador Actuator `openData` com detalhes; status agregado continua UP.
2. Health DOWN se a base própria estiver vazia.
3. Endpoint público novo `/v1/places/coverage`.

**Adotado: 1.** DOWN derrubaria o probe do Render e o serviço não atenderia. Contagens de origem não são segredo. URI completa não entra no health.

### G. Catch-up versus subida bloqueante

1. Rodar o pipeline antes do health ficar pronto.
2. Health UP, catch-up em thread daemon.
3. Ingerir na primeira request de discover.

**Adotado: 2.** Deploy e wake não podem esperar Overpass. Discover não paga ingestão.

### H. Quota do destino provisionado

1. Sem quota até alguém inserir (fallback Google desligado).
2. Default 150/dia e pico 2.5, iguais ao lançamento; sem `destination_peak_period` nacional.
3. Copiar o calendário de picos de Gramado/Canela.

**Adotado: 2.** Fallback e selo da #67 exigem quota. Pico copiado seria regra de um destino só. `save` de cobertura preserva a quota.

### I. `live-enabled` default

1. Default `false`; produção só ingere depois que o Marlon liga a env.
2. Default `true`; teste desliga em `src/test/resources/application.yaml`.
3. Default `true` inclusive no teste, com rede real no `verify`.

**Adotado: 2.** Produção cura no próximo deploy mesmo se a URI OSM continuar vazia. `verify` permanece offline. Catch-up de teste também desligado no yaml de teste; ITs ligam explicitamente. As URI sample do yaml de teste permanecem.

### J. Disparo admin com jobs desligados

1. POST admin só funciona com `VOY_JOBS_ENABLED=true`.
2. POST admin roda o job mesmo com a flag off; catch-up e cron continuam atrás da flag.

**Adotado: 2.** Recuperação operacional não depende do cron. Catch-up em ambiente local/teste continua quieto com a flag off.

### K. Número da migration

1. Editar V31/V28 para nascer destino nacional.
2. `V47__job_run.sql` nova; V1–V46 intactas; renumerar no merge se outra irmã publicar V47 antes.

**Adotado: 2.** Migration aplicada não se edita. Sem seed geográfico novo.

### L. Cadastur e FSQ sem URI

1. Inventar URL live e geocodificar endereço.
2. URI vazia = lista vazia, job segue; OSM live preenche a base.
3. Exigir as URI no Render antes do merge.

**Adotado: 2.** O adapter atual já devolve vazio sem URI. Sem geocode e sem XLSX neste passo. Checklist pede extrato com coordenada se o time quiser FSQ/Cadastur na base.

### M. `syncAll` versus live nacional

1. `readAll()` live baixa o país e filtra por destino.
2. Live OSM implementa `readWithin` por bbox de destino; `syncAll` live não chama `readAll()` nacional.

**Adotado: 2.** O código atual de `syncAll` chama `readAll()` uma vez. Consulta nacional no Overpass ou Parquet FSQ estoura o free plan. Arquivo com URI preenchida continua no `readAll()` atual, já limitado por `max-bytes`. Live OSM parte o bbox em tiles de 0,12°, persiste cada tile e para só em `max-tiles` (default 48), sem teto acumulado de elementos.

### N. Pipeline e os jobs de infrastructure

1. `JobPipelineService` de domain injeta as classes `*Job`.
2. Domain depende de `JobRunnerPort`; `JobRunnerAdapter` em infrastructure chama os jobs.

**Adotado: 2.** `ArchitectureFitnessTest` proíbe domain → infrastructure.

### O. Órfão `RUNNING` depois do sleep

1. 409 eterno até intervenção manual.
2. `locked_until` (default 45 min); na subida e no próximo disparo, `RUNNING` expirado vira `FAILED`.

**Adotado: 2.** Sem isso a hibernação no meio do catch-up impede cron, catch-up e admin.

## Checklist de infra (Marlon)

Este código **não** altera o Render. Depois do merge/deploy:

- [ ] Confirmar no dashboard, sem mudar plano ainda: `VOY_JOBS_ENABLED=true` (já ligado desde 25/12).
- [ ] OSM: deixar `VOY_OPENDATA_OSM_URI` vazio (live Overpass) **ou** preencher URI de extrato + `VOY_OPENDATA_ALLOWED_HOSTS`.
- [ ] FSQ OS e Cadastur: só entram na base com URI de extrato **com latitude/longitude**. O dump oficial do Cadastur não serve no adapter atual.
- [ ] Garantir `VOY_OPENDATA_LIVE_ENABLED=true` (default do yaml novo) e que o egress do serviço alcança `overpass-api.de`.
- [ ] Acordar o serviço (`GET /actuator/portal-admin/health`) e conferir `components.openData`: jobs enabled, modo OSM `LIVE` ou `FILE`, pipeline não atrasado depois do catch-up.
- [ ] Se o login admin (#83) estiver ok: `POST /v1/admin/jobs/pipeline/run` e `GET /v1/admin/jobs` até `SUCCEEDED`.
- [ ] Repetir o discover do QA em Gramado e conferir `origin` diferente de só `GOOGLE`.
- [ ] Hibernação: o catch-up cobre o free plan. Plano sem sleep, ou keep-alive no horário do cron, continua opcional e **não** é feito por este PR de código.
- [ ] Não ligar `voy.places.v2.nearby-enabled` neste passo (#82).

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Ranking local-first (#80), nearby V2 (#82), login admin (#83), fotos, paginação, recomendações, busca.
- First-party, lista manual de hotspot, curadoria preenchendo `is_chain`, seed de curador, coluna/tabela admin nova.
- Geocode do Cadastur oficial, parser XLSX, download do Parquet nacional FSQ.
- Abrir PR, merge, comentário em issue, mudança de plano/env ao vivo no Render.
- Revisão jurídica Overpass além de User-Agent, allowlist e teto de bytes.

## Próximo passo

Implementação em `/speckit.lean-checks` numa janela que **não** escreveu este plano e **não** fez estes lean-checks. `checks.md` desta pasta lista C1–C14 para `/speckit.verify`. Sem pull request neste passo de plano.
