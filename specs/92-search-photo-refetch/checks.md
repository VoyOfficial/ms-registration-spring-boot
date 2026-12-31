# Checks — Busca local-first e reuso de foto (Issue #92)

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: Com 20 lugares publicados no raio de 5 km cujo `google_types` contém `restaurant`, foto principal já em `place_photos` e nome sem o termo `restaurante`, `POST /v1/places/search?place=restaurante` devolve 200 com 20 itens e não chama Text Search nem `fetchListPhoto`.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,SearchPhotoRefetchHttpPostgresTest`
- [ ] C2: A segunda chamada idêntica também não chama Google nem baixa foto; `photo` vem do banco.
  - Prova: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest`
- [ ] C3: Termo livre (`Pizza`, `Hard Rock`) continua no match por nome; 20 hits de nome no raio pulam o Google, como hoje.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,SearchPlacesRadiusIntegrationTest,PlaceSearchFilterMapperTest`
- [ ] C4: Página local incompleta chama `textSearchWithoutPhotos` (não o `textSearch` que baixa foto de cada hit). Hits com `googlePlaceId` já gravado reusam a linha e a foto locais.
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,GooglePlacesAdapterTest,GooglePlacesAdapterMockTest,SearchPhotoRefetchHttpPostgresTest`
- [ ] C5: Depois da ordenação e da paginação, a busca baixa foto de lista só das linhas da página atual que ainda não têm banner, dentro de `voy.places.search.photo-budget-ms`. Hit fora da página não dispara download. Foto nova é gravada em `place_photos` (único por `(place_id, photo_reference)` da V42).
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,SearchPhotoRefetchHttpPostgresTest`
- [ ] C6: `PlaceResponse.photo` permanece base64 cru, sem API key e sem galeria. Esta issue não troca o campo para URL.
  - Prova: `./mvnw test -Dtest=PlaceResponseTest,SearchPhotoRefetchHttpPostgresTest`
- [ ] C7: Raio 5 km, `types`, ordenação, page size 20, 204 vazio e 200 de fim de página permanecem. Token e ordem da página 2 não são reescritos aqui (#94).
  - Prova: `./mvnw test -Dtest=SearchPlacesServiceTest,SearchPlacesRadiusIntegrationTest,PlaceSearchControllerTest`
- [ ] C8: `/discover`, `/recommendations` e o attach de foto do fallback V2 não mudam (#98). Nearby V1 não muda.
  - Prova: `git diff develop...HEAD -- src/main/java/br/voy/domain/service/DiscoverPlacesService.java src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java src/main/java/br/voy/domain/service/GoogleFallbackService.java src/main/java/br/voy/domain/service/GetNearbyPlacesService.java` vazio; `./mvnw test -Dtest=DiscoverPlacesServiceTest,GetRecommendedPlacesServiceTest,GoogleFallbackServiceTest,GetNearbyPlacesServiceTest`
- [ ] C9: Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
  - Prova: `git diff develop...HEAD -- src/main/resources/db/migration` vazio
- [ ] C10: Provas HTTP da issue contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham os critérios 1, 2, 4 e 5.
  - Prova: `./mvnw test -Dtest=SearchPhotoRefetchHttpPostgresTest` com `IT_DATASOURCE_*` e schema Flyway real
- [ ] C11: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção do diff de `src/main` e `wc -l` nos arquivos do Landing
- [ ] C12: `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` verde.
  - Prova: `./mvnw clean verify` e `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,OpenApiDocsSmokeTest`

## Handoff

- Plano: specs/92-search-photo-refetch/plan.md
- Landing: `SearchPlacesService`, `PlaceSearchFilterMapper`, `GooglePlacesPort.textSearchWithoutPhotos`, `GooglePlacesAdapter`, `GooglePlacesAdapterMock`, `application.yaml` (`voy.places.search.photo-budget-ms`); OpenAPI da busca só se a descrição mudar; testes `SearchPlacesServiceTest`, `PlaceSearchFilterMapperTest`, `GooglePlacesAdapterTest`, `GooglePlacesAdapterMockTest`, `SearchPhotoRefetchHttpPostgresTest`, `SearchPlacesRadiusIntegrationTest`, `PlaceSearchControllerTest`, `PlaceResponseTest`
- Fora de escopo: paginação/#94, token inválido/#86, fotos de discover e recommendations/#98, `GoogleFallbackService`, nearby V1, troca de `photo` para URL, `HardExclusionPolicy` na busca, quota Google na busca, migration V47, app mobile, `varchar(50)`/#91
- Verificador: `/speckit.verify` numa sessão que não implementou este código
