# Base própria vazia: ingestão aberta, destinos automáticos e jobs verificáveis (Issue #81)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #81 (QA 31/12/2026, produção Render, `develop` @ `6fcf079`) + spec `specs/67-v2-nearby-local-first/` + decisões da #67 (`7654957975`, C4 `7894774872`, 21/12 `7912476936` / `7912608991` / `7912609407` / `7912610275` / `7912610676`) + login #72, rate limit #73, senha forte #75.
> Branch: `fix/81-open-data-base`. Slug: `specs/81-open-data-base/plan.md`.
> Feedforward: Work Item `ISSUE-81` **não existe**. Sessão da Issue **não existe**. Parent: `ISSUE-67` (V2 nearby local-first, work item ainda `in-progress` no vault). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs do mesmo QA (#80–#99) correm em paralelo. Este plano **não** altera ranking local-first (#80) nem o contrato/flag do nearby (#82).
> Marlon pediu execução autônoma: cada ponto em aberto tem opções, recomendação adotada e registro em **Decisões acordadas**.

## Problem

Quem sofre: o usuário do discover V2 e o time que precisa da regra local-first da #67. Em produção, `GET /v1/places/discover` em Gramado (`-29.3746`, `-50.8764`) devolveu **272/272** itens com `origin=GOOGLE`. Nenhum veio de OSM, Foursquare OS, Cadastur ou curador. `isLocal` e `inObservation` ficaram `false`. Sem base própria, o LocalScore não tem o que priorizar.

O que falha hoje, no código em `6fcf079`:

- `VOY_OPENDATA_OSM_URI`, `VOY_OPENDATA_FSQ_OS_URI`, `VOY_OPENDATA_CADASTUR_URI` e `VOY_OPENDATA_ALLOWED_HOSTS` estão vazios. `FileOpenDataAdapter.readBytes()` devolve payload vazio quando a URI falta, e o job registra `created 0` sem erro.
- `render.yaml` e a tabela de env do README **não listam** essas quatro variáveis nem deixam `VOY_JOBS_ENABLED` no blueprint.
- Os 8 jobs só disparam por `@Scheduled` (03:00–05:30). O plano free do Render hiberna depois de ~15 min sem tráfego. A inferência do QA (jobs noturnos não rodaram) **não foi confirmada no banco**; não existe registro de última execução.
- Não há endpoint nem comando seguro para disparar um job. Os beans existem com a flag desligada, mas só o cron chama `scheduled()`.
- `OpenDataIngestionService.syncAll()` só percorre `destinationRepository.findAll()`. A única linha de produção nasce na V31 (`gramado-canela`). São Paulo e Porto Alegre, também no QA, não têm destino: mesmo com extrato nacional, a ingestão não cria lugar fora do polígono seed.
- `RelationalDestinationRepository.save` grava o destino e **não** grava `destination_quota`. Destino novo sem quota continua sem fallback (#67) e sem selo útil.
- Health do Actuator não diz se a fonte aberta está configurada, se os jobs estão ligados, nem quando cada job rodou pela última vez.

Verdade desejada: a base própria passa a ter lugares OSM (e FSQ OS / Cadastur quando a fonte devolver linha) em **qualquer** município consultado, sem lista manual de destino, sem seed de hotspot e sem curador preenchendo pipeline. Os jobs rodam no cron **e** no catch-up depois que o serviço acorda, **e** por disparo admin. Cada execução fica gravada. Health e log de subida mostram o estado. Ranking (#80) e nearby (#82) continuam nas irmãs.

## Flow

1. **Subida.** Depois do Flyway (V1–V47), `OpenDataStartupLogger` registra, sem URI completa e sem segredo: jobs on/off, modo de cada fonte (`FILE` / `LIVE` / `OFF`), `live-enabled`, se o último pipeline `SUCCEEDED` está fresco. Health continua **UP** (o path do Render não pode cair).
2. **Discover** `GET /api/registration/v1/places/discover?latitude&longitude` → `PlaceController` → `DiscoverPlacesUseCase` → `DiscoverPlacesService`. Antes de ler a base, `DestinationProvisionService.ensure(lat, lon)`:
   - se `DestinationResolver` já acha destino (polígono + buffer 3 km), segue;
   - senão busca o limite administrativo municipal no OSM (Overpass), grava `destination` + `destination_quota` (150 / 2.5, iguais ao seed de lançamento, **sem** `destination_peak_period` copiado de Gramado), slug estável `osm-{relationId}`;
   - falha, timeout ou polígono vazio: **não** cria destino; o discover segue o contrato atual (pode 204). Sem 5xx por OSM fora.
   - a request **não** espera ingestão Overpass de POI.
3. **Catch-up.** Com `voy.jobs.enabled=true`, `ApplicationReadyEvent` agenda o pipeline se não houver `PIPELINE` `SUCCEEDED` nas últimas 20 h. Roda em thread daemon, **depois** do health UP. Ordem: provisionar destinos a partir de lugares com `destination_id` nulo (cluster municipal) → `OpenDataSyncJob` → `CadasturSyncJob` → `EntityResolutionJob` → `DestinationBackfillJob` → `TouristHotspotDerivationJob` → `LocalScoreRecomputeJob` → `CoverageReportJob`. `GoogleRevalidationJob` fica de fora do catch-up diário (cron mensal + disparo admin).
4. **Cron.** Os 8 `@Scheduled` atuais permanecem, atrás de `VOY_JOBS_ENABLED`. Cada `scheduled()` passa a gravar `job_run`. Lock impede sobrepor catch-up, cron e admin.
5. **Ingestão.** URI de arquivo preenchida: adapter atual (classpath / path / HTTPS + allowlist). URI vazia e `live-enabled=true`: OSM consulta Overpass no bbox do destino (nós/ways com `name` e `tourism`/`amenity`/`shop`, `out center`); Cadastur baixa o CSV público do Ministério do Turismo, filtra pelo bbox e cacheia o texto na JVM até o processo dormir; FSQ OS **não** baixa o Parquet nacional (estoura 512 MB) e só ingere se `VOY_OPENDATA_FSQ_OS_URI` apontar para um extrato. Uma fonte aberta com taxa > 0 carimba `coverage_verified_at` (#67, 21/12).
6. **Admin dispara.** `POST /v1/admin/jobs/pipeline/run` ou `POST /v1/admin/jobs/{jobName}/run` → 202 + `runId`. Sem `X-User-Token` → 401. Autenticado sem papel ADMIN → 403. `jobName` desconhecido → 404. Já existe `RUNNING` → 409. A execução é assíncrona. `GET /v1/admin/jobs` lista a última corrida de cada job. `GET /v1/admin/jobs/runs/{runId}` detalha uma corrida.
7. **Health.** `GET /actuator/portal-admin/health` inclui o componente `openData`: origens publicadas (`OSM`, `FSQ_OS`, `CADASTUR`, `CURATOR`, `GOOGLE`), destinos, jobs enabled, último sucesso do pipeline, modo das fontes. Continua público, como hoje. Sem token, sem senha, sem URI com query string.
8. **Erro de fonte.** Download acima de `voy.opendata.max-bytes` (default 32 MiB), host fora da allowlist, timeout ou HTTP ≥ 400: aquela fonte falha, `job_run.status=FAILED`, as outras fontes seguem. Discover não quebra.

## Impact

**Muda**

- Discover provisiona destino municipal OSM quando a coordenada ainda não cai em nenhum polígono.
- Ingestão OSM (e Cadastur, com filtro) funciona sem arquivo hospedado, no modo live.
- Pipeline de catch-up no wake, disparo admin, lock e tabela `job_run`.
- Health e log de subida passam a denunciar base vazia / fonte `OFF` / job atrasado.
- README, `render.yaml` e `docs/remote-deploy.md` documentam as env de dados abertos e jobs.
- `DestinationRepository.save` passa a persistir quota quando o domínio traz `dailyGoogleCalls`.

**Não muda**

- Contrato V1 de `GET /v1/places` (raio 5 km, paginação, token). Flag `voy.places.v2.nearby-enabled` continua `false` (#82).
- Fórmula do LocalScore, `LocalRelevanceComparator`, filtro de tipo, rebaixamento de rede/zona (#80).
- Google como descoberta: continua último recurso, só com destino + cobertura + quota.
- TTL 30 dias, stale-while-revalidate, `is_chain` só na ingestão, hotspots só `OSM_DERIVED`, Tripadvisor só Location ID, first-party fora do MVP.
- Login, JWT, rate limit, política de senha, dedup admin, curadoria.
- Plano, instância e env **ao vivo** no Render: este trabalho não chama a API do Render.
- Migrations V1–V46. Sem seed novo de destino, hotspot, curador ou `is_chain`.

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
| `OpenDataIngestionService`, adapters OSM/FSQ/Cadastur, `FileOpenDataAdapter` | **Editar** — live quando URI vazia; teto de bytes; OSM `readWithin` via Overpass bbox |
| `DestinationResolver`, `DestinationAssignment`, `CoverageReportService`, `LocalScoreCalculator` | **Reuso** |
| `DestinationRepository` / `RelationalDestinationRepository` | **Editar** — `save` persiste quota |
| `PlaceDedupResolveService` (ADMIN + `CurrentUserPort`) | **Reuso de padrão** no disparo admin |
| `JobsSchedulingConfig` | **Reuso** — cron continua atrás da flag |
| `DiscoverPlacesService` | **Editar só** a chamada `ensure` (overlap #80) |
| `DestinationProvisionService` | **Criar** em `domain` |
| `OsmAdminBoundaryPort`, `OpenDataLiveFetchPort` (ou métodos novos em `OpenDataSourcePort`) | **Criar** |
| `JobRunRepository`, `JobLockPort`, `JobPipelineService`, `JobTriggerUseCase` | **Criar** |
| `AdminJobController` | **Criar** |
| `OpenDataHealthIndicator`, `OpenDataStartupLogger`, `JobCatchUpListener` | **Criar** em `infrastructure` |
| Overpass / Nominatim-equivalente de limite municipal | **Criar** adapter; testes usam fixture, sem rede no `verify` |
| FSQ Parquet nacional ao vivo | **Não criar** |
| Fila Redis, cron Render, keep-alive pago | **Não criar** neste código |

Busca de reuso: não há `JobRun`, disparo admin de job, health de dados abertos, nem criação automática de `destination`. Os samples `classpath:opendata/*-sample.json` de teste **não** são fonte de produção.

## Surface

Contexto: `/api/registration`.

**`GET /v1/places/discover`**

Contrato HTTP igual (200 / 204 / 400 / 422 de token). Efeito novo: coordenada sem destino tenta provisionar o município. A primeira resposta depois do provisionamento ainda pode vir só com Google ou 204 até o pipeline ingerir e carimbar cobertura. Pedido seguinte, com base OSM publicada, passa a devolver `origin=OSM` (e demais origens abertas quando houver).

**`POST /v1/admin/jobs/{jobName}/run`**

`jobName`: `open-data-sync` \| `cadastur-sync` \| `entity-resolution` \| `destination-backfill` \| `tourist-hotspot` \| `local-score` \| `coverage-report` \| `google-revalidation` \| `pipeline`.

| Status | Quando |
| --- | --- |
| 202 | Aceito. Corpo `{ "runId", "jobName", "status": "RUNNING" }` |
| 401 | Sem usuário (`error.auth.unauthenticated`) |
| 403 | Sem papel ADMIN (`error.auth.forbidden`) |
| 404 | `jobName` desconhecido (`job.unknown`) |
| 409 | Já há execução `RUNNING` (`job.already.running`) |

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
    cadastur-live-url: ${VOY_OPENDATA_CADASTUR_LIVE_URL:https://dados.turismo.gov.br/dataset/cadastur/resource/cadastur.csv}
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
```

Allowlist efetiva no modo live = `VOY_OPENDATA_ALLOWED_HOSTS` ∪ hosts das URLs live configuradas (`overpass-api.de`, host do CSV Cadastur). Arquivo HTTPS continua exigindo allowlist explícita, como na #67. Sem segredo novo. `JWT_HMAC_SECRET` e tokens seguem env.

`src/test/resources/application.yaml`: `live-enabled: false` e `catch-up-enabled: false`, para o `verify` não falar com a internet e não disparar pipeline no `@SpringBootTest`.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo de plano.

**domain**

- `service/DestinationProvisionService.java` — resolve ou cria destino municipal + quota
- `service/JobPipelineService.java` — ordem do pipeline, lock, registro
- `usecase/JobTriggerUseCase.java` + `service/JobTriggerService.java` — ADMIN, 202/409
- `ports/OsmAdminBoundaryPort.java`
- `ports/JobLockPort.java`
- `repository/JobRunRepository.java`
- `repository/DestinationRepository.java` — `save` com quota
- `entity/JobRun.java`, `entity/JobName.java`, `entity/JobTrigger.java`, `entity/JobRunStatus.java`
- `exception/JobUnknownException.java`, `JobAlreadyRunningException.java`, `JobRunMissingException.java`
- `service/OpenDataIngestionService.java` — live/arquivo; destino novo entra no `findAll`
- `service/DiscoverPlacesService.java` — só `destinationProvisionService.ensure(...)` no início do discover

**application**

- `controller/AdminJobController.java` + request/response mínimos
- `controller/PlaceController.java` — intacto se o service já chama `ensure`
- `advice/ExceptionHandlerAdvice.java` — 404/409 dos jobs (hoje 764 linhas; cabe no teto de 1000)

**infrastructure**

- `ingestion/OsmExtractAdapter.java`, `CadasturAdapter.java`, `FileOpenDataAdapter.java` — live, teto, bbox
- `ingestion/FsqOsPlacesAdapter.java` — live sem URI continua lista vazia (não baixa Parquet nacional)
- `ingestion/OverpassOpenDataClient.java`, `OsmAdminBoundaryAdapter.java`, `CadasturLiveClient.java`
- `job/*Job.java` — `scheduled()` grava `job_run` via pipeline/recorder
- `job/JobCatchUpListener.java`
- `config/OpenDataStartupLogger.java`
- `config/OpenDataHealthIndicator.java`
- `repository/relational/RelationalDestinationRepository.java` — quota no save
- `repository/relational/JdbcJobRunAdapter.java`, `JdbcJobLockAdapter.java`
- `resources/application.yaml`
- `resources/messages.properties`
- `db/migration/V47__job_run.sql` — `registration.job_run` (`id`, `job_name`, `trigger`, `status`, `started_at`, `finished_at`, `created_count`, `error_message` varchar(500)) + `registration.job_lock` (`lock_name` PK, `locked_until`, `owner`). Sem segredo. Sem URI. Sem e-mail.

**docs / config de deploy (código, não dashboard)**

- `README.md` — quatro env de dados abertos, live, max-bytes, catch-up, disparo admin
- `render.yaml` — declara as env (valores vazios ou defaults; `VOY_JOBS_ENABLED=true` no blueprint de produção). Não aplica o blueprint.
- `docs/remote-deploy.md` — smoke: health `openData`, contagem de origem
- `docs/changes/2026-12-31-open-data-base.md`

**testes** (Postgres real + Flyway, `IT_DATASOURCE_*`, banco `voy_nearby_v2_it`; H2 e Mockito sozinhos não fecham)

- `DestinationProvisionServiceTest` — destino existente não duplica; fixture de limite cria slug `osm-{id}` + quota 150/2.5; falha OSM não cria linha
- `JobPipelineServiceTest` — ordem; lock; falha de uma fonte não aborta as outras
- `JobTriggerServiceTest` — 401/403/404/409
- `AdminJobControllerTest` — MockMvc 202/401/403
- `OpenDataLiveOsmPostgresIT` — URI OSM vazia, live ligado, Overpass **stub HTTP local** (não a internet), destino fixture, discover Gramado-equivalente passa a ter `origin=OSM`; segunda corrida idempotente
- `DestinationProvisionPostgresIT` — coordenada de São Paulo sem destino prévio cria município; ingest stub grava OSM; `gramado-canela` da V31 permanece
- `JobRunPostgresIT` — catch-up e POST admin gravam `SUCCEEDED`; restart do contexto no mesmo Postgres mantém a última corrida
- `OpenDataHealthPostgresIT` — health `openData` mostra jobs, modo da fonte e contagem OSM > 0 depois da ingestão stub; status agregado UP; corpo sem URI com credencial
- `CadasturLiveIngestPostgresIT` — URI Cadastur vazia, CSV stub local, linha no bbox vira `origin=CADASTUR`; FSQ sem URI não dispara download
- `JobCatchUpPostgresIT` — jobs on, último sucesso ausente → pipeline roda; sucesso fresco → não roda; jobs off → não roda
- `FileOpenDataAdapterMaxBytesTest` — payload acima do teto falha a fonte
- `JobsSchedulingEnabledTest` / `DisabledTest` continuam verdes; beans dos 8 jobs seguem presentes com a flag off; disparo admin funciona com a flag off
- `NearbyV2OpenDataIngestPostgresTest` continua verde com URI classpath (modo arquivo)
- `ArchitectureFitnessTest`, `ApiDocumentationValidatorTest`, `OpenApiDocsSmokeTest`
- `./mvnw clean verify` verde

**fora do Landing**

- `LocalScoreCalculator`, `LocalRelevanceComparator`, `LocalPlaceSignals`, `HardExclusionPolicy`, `GetNearbyPlacesService`, `voy.places.v2.nearby-enabled`
- Qualquer migration V1–V46
- Seed de destino além da V31 já aplicada; lista manual de hotspot; coluna `is_admin`; seed de curador
- Download do Parquet nacional FSQ OS
- Chamada à API/dashboard do Render
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas

## Criteria

1. Com URI OSM vazia e `live-enabled=true`, o pipeline (catch-up, cron ou admin) persiste lugares `origin=OSM` dentro do polígono + 3 km. Discover no ponto de Gramado do QA deixa de ser 100% `GOOGLE` depois de uma ingestão bem-sucedida. A segunda corrida é idempotente.
2. Coordenada fora de qualquer destino (ex.: São Paulo do QA) provisiona município OSM automaticamente, com quota default, sem seed e sem ação de curador. Falha do OSM não cria destino e não derruba o discover.
3. FSQ OS sem URI não baixa Parquet nacional e não quebra o job. Cadastur live, quando o CSV responde, filtra pelo bbox e grava `origin=CADASTUR`. Uma fonte aberta com taxa > 0 carimba cobertura.
4. Arquivo com URI preenchida continua no adapter atual (classpath/HTTPS + allowlist). Payload acima de `max-bytes` falha só aquela fonte.
5. Catch-up: `VOY_JOBS_ENABLED=true` e pipeline sem sucesso em 20 h dispara o pipeline depois do health UP. Sucesso fresco não redispara. Jobs off não dispara catch-up. `GoogleRevalidationJob` não entra no catch-up diário.
6. `POST /v1/admin/jobs/{jobName}/run` exige admin (401/403), devolve 202, 404 para nome inválido, 409 se já há `RUNNING`. Funciona com `voy.jobs.enabled=false`. `GET /v1/admin/jobs` mostra a última corrida.
7. Toda execução (cron, catch-up, admin) grava `job_run` no Postgres. Novo contexto Spring no mesmo banco ainda lê a última corrida.
8. Health `openData` expõe jobs enabled, modo das fontes e contagem por origem, sem segredo. Status do health continua UP para o probe do Render. Log de subida denuncia fonte `OFF` e pipeline atrasado, sem URI com credencial.
9. README, `render.yaml` e `docs/remote-deploy.md` listam `VOY_OPENDATA_*`, live, catch-up e `VOY_JOBS_ENABLED`. Este trabalho não altera o serviço Render ao vivo.
10. Nenhuma migration V1–V46 é editada. Schema novo só em `V47__job_run.sql` (renumerar no merge se outra irmã tomar V47). Sem segredo na migration.
11. Ranking local-first (#80) e nearby (#82) ficam intactos: `LocalRelevanceComparator`, `GetNearbyPlacesService` e `nearby-enabled` fora do diff. `DiscoverPlacesService` só ganha o `ensure`.
12. ITs da issue contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham ingestão, provisionamento, `job_run` nem health.
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
14. `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e OpenAPI dos endpoints novos verdes.

## Decisões acordadas

Marlon pediu plano autônomo. Cada item lista opções, a recomendação e o valor adotado. Criteria 1–14 assumem estes valores.

### A. Fonte aberta sem arquivo hospedado

1. Só documentar URI de extrato regional de Gramado/Canela e pedir para o Marlon hospedar o arquivo.
2. URI de arquivo quando preenchida; URI vazia + live: OSM via Overpass no bbox do destino; Cadastur via CSV público filtrado; FSQ OS só com URI (Parquet nacional não cabe em 512 MB).
3. Exigir as três URI de arquivo antes de qualquer ingestão.

**Adotado: 2.** Escala para qualquer município. O selo da #67 aceita uma fonte; OSM live basta para Gramado e para cidade nova. FSQ entra quando houver extrato que caiba no teto de bytes. Allowlist de arquivo HTTPS permanece. Hosts live entram na allowlist efetiva.

### B. Destinos além de Gramado/Canela

1. Manter só o seed V31; outras cidades seguem só Google.
2. Endpoint admin para cadastrar destino (trabalho manual por lugar).
3. Provisionar município pelo limite administrativo OSM no discover e no catch-up (lugares com `destination_id` nulo), com quota default 150 / 2.5 e sem copiar picos de Gramado.

**Adotado: 3.** A V31 já rejeitou seed de curador; lista manual de destino tem o mesmo problema. Discover não espera a ingestão de POI. Falha OSM não cria destino.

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
2. Postgres `job_run` + `job_lock` em V47.
3. Só log.

**Adotado: 2.** Sobrevive a hibernação e restart, como os contadores da #73. Sem Redis.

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

**Adotado: 2.** Fallback e selo da #67 exigem quota. Pico copiado seria regra de um destino só.

### I. `live-enabled` default

1. Default `false`; produção só ingere depois que o Marlon liga a env.
2. Default `true`; teste desliga em `src/test/resources/application.yaml`.
3. Default `true` inclusive no teste, com rede real no `verify`.

**Adotado: 2.** Produção cura no próximo deploy mesmo se a URI continuar vazia. `verify` permanece offline. Catch-up de teste também desligado no yaml de teste; ITs ligam explicitamente.

### J. Disparo admin com jobs desligados

1. POST admin só funciona com `VOY_JOBS_ENABLED=true`.
2. POST admin roda o job mesmo com a flag off; catch-up e cron continuam atrás da flag.

**Adotado: 2.** Recuperação operacional não depende do cron. Catch-up em ambiente local/teste continua quieto com a flag off.

### K. Número da migration

1. Editar V31/V28 para nascer destino nacional.
2. `V47__job_run.sql` nova; V1–V46 intactas; renumerar no merge se outra irmã publicar V47 antes.

**Adotado: 2.** Migration aplicada não se edita. Sem seed geográfico novo.

## Checklist de infra (Marlon)

Este código **não** altera o Render. Depois do merge/deploy:

- [ ] Confirmar no dashboard, sem mudar plano ainda: `VOY_JOBS_ENABLED=true` (já ligado desde 25/12).
- [ ] Opcional: preencher `VOY_OPENDATA_OSM_URI` / `FSQ_OS` / `CADASTUR` e `VOY_OPENDATA_ALLOWED_HOSTS` se houver extrato hospedado. Com live default true, OSM e Cadastur sobem mesmo com URI vazia.
- [ ] Garantir `VOY_OPENDATA_LIVE_ENABLED=true` (default do yaml novo) e que o egress do serviço alcança `overpass-api.de` e o host do CSV Cadastur.
- [ ] Acordar o serviço (`GET /actuator/portal-admin/health`) e conferir `components.openData`: jobs enabled, modo `LIVE` ou `FILE`, pipeline não atrasado depois do catch-up.
- [ ] Se o login admin (#83) estiver ok: `POST /v1/admin/jobs/pipeline/run` e `GET /v1/admin/jobs` até `SUCCEEDED`.
- [ ] Repetir o discover do QA em Gramado e conferir `origin` diferente de só `GOOGLE`.
- [ ] Hibernação: o catch-up cobre o free plan. Plano sem sleep, ou keep-alive no horário do cron, continua opcional e **não** é feito por este PR de código.
- [ ] Não ligar `voy.places.v2.nearby-enabled` neste passo (#82).

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Ranking local-first (#80), nearby V2 (#82), login admin (#83), fotos, paginação, recomendações, busca.
- First-party, lista manual de hotspot, curadoria preenchendo `is_chain`, seed de curador, coluna/tabela admin nova.
- Abrir PR, merge, comentário em issue, mudança de plano/env ao vivo no Render.
- Revisão jurídica Overpass/Cadastur além de User-Agent, allowlist e teto de bytes.

## Próximo passo

Revisão humana deste `plan.md`. `/speckit.lean-checks` numa sessão seguinte deriva de novo os checks se o plano mudar. Implementação só depois, em janela que não escreveu este plano. `checks.md` desta pasta já lista C1–C14 para `/speckit.verify`.
