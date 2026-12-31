# Checks — Detalhes de lugar local-first

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: `GET /v1/places/{googlePlaceId}` de um lugar publicado na base local responde **200** com nome, endereço, coordenadas e `googlePlaceId`, sem chamar `GooglePlacesPort`.
  - Prova: `./mvnw test -Dtest=GetPlaceDetailsServiceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C2: Os `googlePlaceId` do seed de recomendações V21/V22, inclusive `ChIJSpaceAdvCanelaTest01` enquanto a linha existir, abrem **200** pelo banco mesmo quando o mock do Google lança not found.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C3: `GET /v1/places/{id}` com id interno publicado responde **200**. Id interno inexistente responde **404** `place.missing`, não **422**.
  - Prova: `./mvnw test -Dtest=GetPlaceDetailsServiceTest,PlaceControllerTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C4: Path que não é id interno nem `google_place_id` ainda resolve pelo vínculo `place_source_link` (`source=GOOGLE`).
  - Prova: `./mvnw test -Dtest=GetPlaceDetailsServiceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C5: Miss local de path não numérico consulta o Google. Sucesso → **200**. Not found, zero results ou invalid request → **404** `place.missing`. 429/403/500 do Google permanecem.
  - Prova: `./mvnw test -Dtest=GetPlaceDetailsServiceTest,PlaceControllerTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C6: Linha `PENDING_REVIEW` e cadeia `merged_into_id` sem sobrevivente publicado respondem **404**. Absorvida com sobrevivente publicado devolve o sobrevivente.
  - Prova: `./mvnw test -Dtest=GetPlaceDetailsServiceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C7: Hit local devolve a galeria já gravada em `place_photos`. Sem foto, `photos` é lista vazia. Este GET não baixa foto nova.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C8: `businessHours` ausente no hit local sai como lista vazia, sem 500. `PlaceDetailsResponse` aceita `businessHours` nulo.
  - Prova: `./mvnw test -Dtest=PlaceDetailsResponseTest,GetPlaceDetailsServiceTest && ./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C9: OpenAPI do detalhe documenta id interno ou `googlePlaceId` e **404**. `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,OpenApiDocsSmokeTest` verde.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest,ApiDocumentationValidatorTest,OpenApiDocsSmokeTest`

- [ ] C10: ITs da issue contra Postgres migrado pelo Flyway (V1–V46). Mockito ou H2 sozinhos não fecham o critério.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=PlaceDetailsHttpPostgresTest`

- [ ] C11: Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. #96 continua dona da remoção do registro de teste.
  - Prova: `git diff --name-only origin/develop...HEAD -- src/main/resources/db/migration` vazio

- [ ] C12: Nearby, discover, search e recommendations permanecem com o contrato atual. Esta issue não baixa foto para lista (#98).
  - Prova: `./mvnw test -Dtest=GetNearbyPlacesServiceTest,GetRecommendedPlacesServiceTest,SearchPlacesServiceTest,DiscoverPlacesServiceTest`; inspeção de que o Landing não inclui download de foto de lista

- [ ] C13: Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [ ] C14: `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
  - Prova: `./mvnw clean verify`

## Handoff

- Plano: specs/84-place-details/plan.md
- Landing: `GetPlaceDetailsService`, `PlaceDetails`, `PlaceDetailsResponse`, `PlaceController` (OpenAPI), `GetPlaceDetailsServiceTest`, `PlaceDetailsResponseTest`, `PlaceControllerTest`, `PlaceDetailsHttpPostgresTest`, `OpenApiDocsSmokeTest`
- Fora de escopo: #96 remoção do seed de teste, #98 fotos das listas, ingestão/jobs (#81), ranking local-first (#80/#82), migration, persistir fallback Google, recriar `business_hours`
- Verificador: `/speckit.verify` numa sessão que não implementou este código
