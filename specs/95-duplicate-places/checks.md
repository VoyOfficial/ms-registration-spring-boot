# Checks — Deduplicar nomes em idiomas diferentes no mesmo endereço

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [x] C1: Dois lugares publicados com nomes normalizados diferentes, mesma rua, mesmo número de porta e categoria/`google_types` específicos compatíveis recebem score efetivo ≥ 0,85 e `decide` devolve `AUTO_MERGE`. Núcleo igual casa mesmo sem tipo de logradouro nos dois lados. Com tipo específico em pelo menos um lado o teto é 150 m; só com categoria o teto é 50 m.
  - Prova: `./mvnw test -Dtest=EntityResolutionServiceTest#crossLanguageSameAddressAutoMerges,EntityResolutionServiceTest#addressRuleRequiresNumberAndDistance`

- [x] C2: A regra vale para qualquer par de nomes e qualquer destino. Nenhum código de produção cita Gramado, Canela, `"Fonte do Amor Eterno"`, `"Eternal Love Fountain"`, id 3 ou id 33.
  - Prova: `./mvnw test -Dtest=DomainLaunchAreaNamingTest,EntityResolutionServiceTest#crossLanguageSameAddressAutoMerges`; inspeção de `src/main/java` e `src/main/resources` sem esses literais no Landing da #95 (`DomainLaunchAreaNamingTest` só varre `domain` e só `gramado`/`canela`)

- [x] C3: Sem número de porta, porta diferente, CEP como porta, ruas diferentes com o mesmo número, `São Pedro`/`Dom Pedro` contra `Pedro`, tipos de logradouro diferentes, núcleo só com cidade, distância acima do teto da evidência, complemento diferente, ou categorias/`google_types` específicos incompatíveis não disparam a regra de endereço. Núcleo igual casa mesmo sem tipo de logradouro nos dois lados. Tipos genéricos não contam como overlap. A fórmula nome/distância/categoria e as faixas 0,85 / 0,65 continuam nesses pares.
  - Prova: `./mvnw test -Dtest=PlaceAddressNormalizerTest,EntityResolutionServiceTest#addressRuleRequiresNumberAndDistance,EntityResolutionServiceTest#incompatibleCategoriesStayOnNameScore,EntityResolutionServiceTest#genericGoogleTypesDoNotAddressMerge,EntityResolutionServiceTest#decidesByThreshold && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#sameNumberDisjointSpecificTypesStaySeparate,DuplicatePlacesDedupIT#v21SeedDoesNotMergeWithGenericGoogleTwin,DuplicatePlacesDedupIT#sameStreetDoorGenericTypesAtNinetySixMetersStaySeparate,DuplicatePlacesDedupIT#sameStreetDoorBeyondExactLimitStaySeparate,DuplicatePlacesDedupIT#differentDoorsAtThirtyMetersStaySeparate,DuplicatePlacesDedupIT#differentStreetsAtNinetySixMetersStaySeparate,DuplicatePlacesDedupIT#incompatibleTypesAtNinetySixMetersStaySeparate`

- [x] C4: `resolveOutstanding` / `EntityResolutionJob` funde o par: menor id sobrevive, o outro recebe `merged_into_id`, vínculos e `google_place_id` seguem a fusão já existente. `resolveIncoming` funde o par de endereço mesmo com outro vizinho de nome mais parecido.
  - Prova: `./mvnw test -Dtest=EntityResolutionFlowTest#jobMergesCrossLanguageSameAddress,EntityResolutionFlowTest#resolveIncomingMergesAddressPairDespiteCloserNameNeighbor && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#jobMergesCrossLanguagePairOnMigratedSchema`

- [x] C5: `GET /v1/places/discover` (e nearby / recommendations, que já ocultam absorvido) devolve um único item para o par curado. A busca por nome não devolve a linha com `merged_into_id`. O teste não exige as posições 28 e 36.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#discoverListsSurvivorOnce,DuplicatePlacesDedupIT#searchOmitsAbsorbedName`

- [x] C6: Fallback / `upsertPreservingOrigin` / `saveIfAbsent` com nome em outro idioma, mesmo endereço e dentro do teto de distância da evidência atualizam o sobrevivente e não inserem linha nova. O nome gravado permanece quando o casamento foi por endereço. Semente sem tipo e gêmeo com tipo específico a ~96 m casam; só categoria a ~96 m não casa.
  - Prova: `./mvnw test -Dtest=PlacePersistServiceTest#upsertKeepsStoredNameOnAddressMatch,PlacePersistServiceTest#saveIfAbsentDoesNotInsertCrossLanguageDuplicate,PlacePersistServiceTest#upsertKeepsStoredNameOnAddressMatchAtExactDistance,PlacePersistServiceTest#saveIfAbsentDoesNotInsertSpecificTypeTwinAtExactDistance,PlacePersistServiceTest#upsertInsertsWhenOnlyCategoryMatchesAtNinetySixMeters,PublishedPlaceAddressMatcherTest#matchesSpecificTypeTwinAtNinetySixMeters,PublishedPlaceAddressMatcherTest#categoryOnlyAtNinetySixMetersDoesNotMatch && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#upsertDoesNotInsertSecondRow,DuplicatePlacesDedupIT#upsertDoesNotInsertSecondRowAtExactDistance,DuplicatePlacesDedupIT#upsertInsertsWhenOnlyCategoryMatchesAtNinetySixMeters`

- [x] C7: Curadoria com nome em outro idioma no mesmo endereço vincula ao lugar existente e não cria linha `CURATOR` duplicada. Semente sem tipo e gêmeo com tipo específico a ~96 m vinculam.
  - Prova: `./mvnw test -Dtest=CurationServiceTest#curationLinksCrossLanguageSameAddress,CurationServiceTest#curationLinksSpecificTypeTwinAtExactDistance && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#curationLinksCrossLanguageSameAddress,DuplicatePlacesDedupIT#curationLinksSpecificTypeTwinAtExactDistance`

- [x] C8: Par `KEPT_SEPARATE` com `resolved_by` nulo é reavaliado e pode fundir, atualizando a linha pelo `id`. Par com `resolved_by` preenchido permanece separado.
  - Prova: `./mvnw test -Dtest=EntityResolutionFlowTest#reevaluatesAutomaticKeptSeparate,EntityResolutionFlowTest#adminKeepSeparateIsNotReopened && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#reevaluatesAutomaticKeptSeparate`

- [x] C9: Depois do ready, com `heal-on-startup=true` e jobs desligados, a cura assíncrona funde duplicatas da regra de endereço. Health pode responder antes do fim. Testes padrão deixam o heal desligado.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#healOnStartupMergesExistingPairWithoutBlockingReady`; inspeção de `src/test/resources/application.yaml` com `heal-on-startup: false`; inspeção de `DedupHealOnStartup` sem `ApplicationRunner` bloqueante e sem chamar `resolveOutstanding`

- [x] C10: Categoria em branco de um lado ainda permite a regra se o outro lado tiver categoria ou tipo específico e o endereço com número e a distância fecharem. O gêmeo Google da fonte traz `tourist_attraction` e fica a ~96 m da semente V21, dentro do teto de 150 m. Tipos genéricos nunca contam como sinal. Tipos específicos dos dois lados exigem um tipo específico em comum. Os dois lados sem categoria e sem tipo específico não fundem só pelo endereço.
  - Prova: `./mvnw test -Dtest=EntityResolutionServiceTest#blankCategoryStillMergesOnAddressWhenOtherHasSpecificType,EntityResolutionServiceTest#disjointGoogleTypesDoNotAddressMerge,EntityResolutionServiceTest#bothBlankCategoryAndTypesDoNotAddressMerge,EntityResolutionServiceTest#blankSeedDoesNotMergeWithGenericGoogleTypes,EntityResolutionServiceTest#genericGoogleTypesDoNotAddressMerge,EntityResolutionServiceTest#addressRuleRequiresNumberAndDistance && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT#healMergesBlankSeedWithSpecificGoogleTwin,DuplicatePlacesDedupIT#v21SeedDoesNotMergeWithGenericGoogleTwin`

- [x] C11: Testes de unidade da regra e ITs contra Postgres migrado pelo Flyway até V46 cobrem fusão, discover HTTP, upsert, cura, falso merge no mesmo número e busca sem absorvido. Mockito ou H2 sozinhos não fecham o critério. A classe de IT termina em `IT` e roda no Failsafe.
  - Prova: `./mvnw test -Dtest=PlaceAddressNormalizerTest,EntityResolutionServiceTest,PublishedPlaceAddressMatcherTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=DuplicatePlacesDedupIT`

- [x] C12: Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [x] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000; `DiscoverHttpPostgresTest` fora do Landing

- [x] C14: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` verde.
  - Prova: `./mvnw clean verify && ./mvnw test -Dtest=ArchitectureFitnessTest`

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões D1–D12 estão em `plan.md` na seção **Decisões acordadas**, com a recomendação adotada.
- Os nomes de método acima são o contrato dos testes a criar na implementação. Se o método nascer com outro nome, o check continua válido desde que a prova execute o mesmo comportamento no Postgres migrado e a classe de integração continue no Failsafe (`*IT`).

## Handoff

- Plano: specs/95-duplicate-places/plan.md
- Landing: `PlaceAddressNormalizer`, `AddressDedupRule`, `PublishedPlaceAddressMatcher`, `PublishedPlaceFinder`, `EntityResolutionService`, `PlacePersistService`, `CurationService`, `DedupHealOnStartup`, `PlaceJpaRepository` (busca sem absorvido), `DedupCandidateRepository` (update pelo id), `application.yaml`, IT Postgres `DuplicatePlacesDedupIT`
- Fora de escopo: ranking local-first (#80/#82), jobs/base própria (#81), dedup 400 vs 422 (#89), merge manual dos ids 3 e 33, dicionário de tradução, migration V47, app mobile, `DiscoverHttpPostgresTest`
- Verificador: `/speckit.verify` numa sessão que não implementou este código
