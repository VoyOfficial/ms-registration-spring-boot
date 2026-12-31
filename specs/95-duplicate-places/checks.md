# Checks — Deduplicar nomes em idiomas diferentes no mesmo endereço

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Dois lugares publicados com nomes normalizados diferentes, mesmo endereço com número de porta, distância ≤ 50 m e categoria/`google_types` compatíveis recebem score efetivo ≥ 0,85 e `decide` devolve `AUTO_MERGE`.
  - Prova: `./mvnw test -Dtest=EntityResolutionServiceTest#crossLanguageSameAddressAutoMerges`

- [ ] C2: A regra vale para qualquer par de nomes e qualquer destino. Nenhum código de produção cita Gramado, Canela, `"Fonte do Amor Eterno"`, `"Eternal Love Fountain"`, id 3 ou id 33.
  - Prova: `./mvnw test -Dtest=DomainLaunchAreaNamingTest,EntityResolutionServiceTest#crossLanguageSameAddressAutoMerges`; inspeção de `src/main/java` sem esses literais no Landing da #95

- [ ] C3: Endereço sem número, número diferente, distância > 50 m, ou categorias/`google_types` preenchidos e incompatíveis não disparam a regra de endereço. A fórmula nome/distância/categoria e as faixas 0,85 / 0,65 continuam nesses pares.
  - Prova: `./mvnw test -Dtest=EntityResolutionServiceTest#addressRuleRequiresNumberAndDistance,EntityResolutionServiceTest#incompatibleCategoriesStayOnNameScore,EntityResolutionServiceTest#decidesByThreshold`

- [ ] C4: `resolveOutstanding` / `EntityResolutionJob` funde o par: menor id sobrevive, o outro recebe `merged_into_id`, vínculos e `google_place_id` seguem a fusão já existente.
  - Prova: `./mvnw test -Dtest=EntityResolutionFlowTest#jobMergesCrossLanguageSameAddress && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupPostgresTest#jobMergesCrossLanguagePairOnMigratedSchema`

- [ ] C5: `GET /v1/places/discover` (e nearby / recommendations / search, que já ocultam absorvido) devolve um único item para o par curado. O teste não exige as posições 28 e 36.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupPostgresTest#discoverListsSurvivorOnce`

- [ ] C6: Fallback / `upsertPreservingOrigin` / `saveIfAbsent` com nome em outro idioma, mesmo endereço e ≤ 50 m atualizam o sobrevivente e não inserem linha nova. O nome gravado permanece quando o casamento foi por endereço.
  - Prova: `./mvnw test -Dtest=PlacePersistServiceTest#upsertKeepsStoredNameOnAddressMatch,PlacePersistServiceTest#saveIfAbsentDoesNotInsertCrossLanguageDuplicate && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupPostgresTest#upsertDoesNotInsertSecondRow`

- [ ] C7: Curadoria com nome em outro idioma no mesmo endereço vincula ao lugar existente e não cria linha `CURATOR` duplicada.
  - Prova: `./mvnw test -Dtest=CurationServiceTest#curationLinksCrossLanguageSameAddress`

- [ ] C8: Par `KEPT_SEPARATE` com `resolved_by` nulo é reavaliado e pode fundir. Par com `resolved_by` preenchido permanece separado.
  - Prova: `./mvnw test -Dtest=EntityResolutionFlowTest#reevaluatesAutomaticKeptSeparate,EntityResolutionFlowTest#adminKeepSeparateIsNotReopened && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupPostgresTest#reevaluatesAutomaticKeptSeparate`

- [ ] C9: Na subida, com `heal-on-startup=true`, `resolveOutstanding` roda mesmo com jobs agendados desligados e funde duplicatas já gravadas. Testes padrão deixam o heal desligado.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupPostgresTest#healOnStartupMergesExistingPair`; inspeção de `src/test/resources/application.yaml` com `heal-on-startup: false`

- [ ] C10: Categoria em branco nos dois lados ainda permite a regra se o endereço com número e a distância fecharem; se os dois tiverem `google_types`, exige pelo menos um tipo em comum.
  - Prova: `./mvnw test -Dtest=EntityResolutionServiceTest#blankCategoriesStillMergeOnAddress,EntityResolutionServiceTest#disjointGoogleTypesDoNotAddressMerge`

- [ ] C11: Testes de unidade da regra e ITs contra Postgres migrado pelo Flyway até V46 cobrem fusão, discover HTTP, upsert e heal. Mockito ou H2 sozinhos não fecham o critério.
  - Prova: `./mvnw test -Dtest=PlaceAddressNormalizerTest,EntityResolutionServiceTest,PublishedPlaceAddressMatcherTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupPostgresTest`

- [ ] C12: Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [ ] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [ ] C14: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` verde.
  - Prova: `./mvnw clean verify && ./mvnw test -Dtest=ArchitectureFitnessTest`

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões D1–D9 estão em `plan.md` na seção **Decisões acordadas**, com a recomendação adotada.
- Os nomes de método acima são o contrato dos testes a criar na implementação. Se a classe nascer com outro nome, o check continua válido desde que a prova execute o mesmo comportamento no Postgres migrado.

## Handoff

- Plano: specs/95-duplicate-places/plan.md
- Landing: `PlaceAddressNormalizer`, `PublishedPlaceAddressMatcher`, `EntityResolutionService`, `PlacePersistService`, `CurationService`, `DedupHealOnStartup`, `application.yaml`, ITs Postgres `DuplicatePlacesDedupPostgresTest`
- Fora de escopo: ranking local-first (#80/#82), jobs/base própria (#81), dedup 400 vs 422 (#89), merge manual dos ids 3 e 33, dicionário de tradução, migration V47, app mobile
- Verificador: `/speckit.verify` numa sessão que não implementou este código
