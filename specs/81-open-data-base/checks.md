# Checks — Base própria vazia (Issue #81)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Com URI OSM vazia e `live-enabled=true`, o pipeline persiste lugares `origin=OSM` no polígono + 3 km, com Overpass no bbox de cada destino. `syncAll` live não dispara `readAll()` nacional. Discover no ponto de Gramado do QA deixa de ser 100% `GOOGLE` depois de ingestão bem-sucedida. A segunda corrida é idempotente.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataLiveOsmPostgresIT` (stub HTTP local; o IT falha se o stub receber consulta sem bbox do destino)

- [ ] C2: Coordenada fora de qualquer destino provisiona município OSM (`admin_level=8`) automaticamente, com quota default, sem seed e sem curador. Falha ou timeout do OSM não cria destino e não derruba o discover. Catch-up provisiona no máximo 20 municípios novos por corrida.
  - Prova: `./mvnw test -Dtest=DestinationProvisionServiceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DestinationProvisionPostgresIT`

- [ ] C3: FSQ OS sem URI não baixa Parquet nacional e não quebra o job. Cadastur sem URI não baixa o dump do Ministério, não geocodifica e não quebra o job. Com URI de extrato com coordenada, o adapter de arquivo grava `FSQ_OS` / `CADASTUR`. OSM live com taxa > 0 carimba cobertura.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataFileUriOffPostgresIT,OpenDataLiveOsmPostgresIT && ./mvnw test -Dtest=NearbyV2OpenDataIngestPostgresTest`

- [ ] C4: Arquivo com URI preenchida continua no adapter atual. Payload acima de `max-bytes` falha só aquela fonte.
  - Prova: `./mvnw test -Dtest=NearbyV2OpenDataIngestPostgresTest,FileOpenDataAdapterMaxBytesTest,FileOpenDataAdapterHostTest`

- [ ] C5: Catch-up com jobs on e pipeline sem sucesso em 20 h dispara depois do health UP. Sucesso fresco não redispara. Jobs off não dispara. `GoogleRevalidationJob` fica fora do catch-up diário. Yaml de teste desliga catch-up e live.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=JobCatchUpPostgresIT && ./mvnw test -Dtest=JobsSchedulingEnabledTest,JobsSchedulingDisabledTest`

- [ ] C6: `POST /v1/admin/jobs/{jobName}/run` exige admin (401/403), devolve 202, 404 para nome inválido, 409 se já há `RUNNING` com lock válido. Funciona com `voy.jobs.enabled=false`. `GET /v1/admin/jobs` mostra a última corrida. `GET /v1/admin/jobs/runs/{runId}` devolve 200 ou 404.
  - Prova: `./mvnw test -Dtest=AdminJobControllerTest,JobTriggerServiceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=JobRunPostgresIT`

- [ ] C7: Toda execução (cron, catch-up, admin) grava `job_run` no Postgres. Novo contexto Spring no mesmo banco ainda lê a última corrida. `RUNNING` com lock expirado vira `FAILED` e não prende o 409.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=JobRunPostgresIT`

- [ ] C8: Health `openData` expõe jobs enabled, modo das fontes e contagem por origem, sem segredo. Status do health continua UP. Log de subida denuncia fonte `OFF` e pipeline atrasado.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataHealthPostgresIT`

- [ ] C9: README, `render.yaml` e `docs/remote-deploy.md` listam `VOY_OPENDATA_*`, live OSM, catch-up e `VOY_JOBS_ENABLED`. README diz que Cadastur/FSQ precisam de URI de extrato com coordenada. O trabalho não altera o serviço Render ao vivo.
  - Prova: inspeção de `README.md`, `render.yaml` e `docs/remote-deploy.md`

- [ ] C10: Nenhuma migration V1–V46 é editada. Schema novo só em `V47__job_run.sql` (renumerar no merge se outra irmã tomar V47). Sem segredo na migration.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` lista só `V47__job_run.sql`; inspeção do SQL sem senha, token ou URI com credencial

- [ ] C11: Ranking local-first (#80) e nearby (#82) ficam intactos: `LocalRelevanceComparator`, `GetNearbyPlacesService` e `nearby-enabled` fora do diff. `DiscoverPlacesService` só ganha o `ensure`.
  - Prova: `git diff origin/develop...HEAD -- src/main/java/br/voy/domain/service/LocalRelevanceComparator.java src/main/java/br/voy/domain/service/GetNearbyPlacesService.java` vazio; `git diff origin/develop...HEAD -- src/main/resources/application.yaml` não altera `nearby-enabled`; inspeção de `DiscoverPlacesService`

- [ ] C12: ITs da issue contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham ingestão, provisionamento, `job_run` nem health.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=OpenDataLiveOsmPostgresIT,DestinationProvisionPostgresIT,JobRunPostgresIT,JobCatchUpPostgresIT,OpenDataHealthPostgresIT,OpenDataFileUriOffPostgresIT`

- [ ] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas. `domain` não importa `infrastructure.job`.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000; `./mvnw test -Dtest=ArchitectureFitnessTest`

- [ ] C14: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e OpenAPI dos endpoints novos verdes.
  - Prova: `./mvnw clean verify && ./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,OpenApiDocsSmokeTest`

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões A–O estão em `plan.md` (Decisões acordadas) e o Criteria assume esses valores.
- Overlap #80/#82/#83 está no Impact; C11 trava o diff de ranking e nearby.
- Checklist de infra do Marlon não vira check de código.
- Cadastur oficial sem coordenada e URL default 404 ficaram fora do live; C3 trava URI vazia sem download.
- Live OSM por bbox (não `readAll` nacional) está em C1.
- Lock expirado / `RUNNING` órfão está em C7.

## Handoff

- Plano: specs/81-open-data-base/plan.md
- Landing: `DestinationProvisionService`, ingestão live OSM por bbox, `JobPipelineService` + `JobRunnerPort`, `AdminJobController`, `job_run` V47, health `openData`, catch-up, README/`render.yaml`
- Fora de escopo: ranking #80, nearby #82, first-party, seed de destino/hotspot/curador, Parquet nacional FSQ, dump oficial Cadastur / geocode / XLSX, mudança ao vivo no Render, PR/merge/comentário GitHub
- Verificador: `/speckit.verify` numa sessão que não implementou este código
