# Checks — Regra local-first no ranking de descoberta

## Coverage

Um item por critério do plano. Nada do Criteria fica sem check. Nada entra aqui sem estar no Criteria.

- [ ] C1: No discover, lugar com `origin` OSM, FSQ_OS, CADASTUR ou CURATOR, ou com vínculo `place_source_link` nessas fontes, aparece antes de lugar só-Google no mesmo raio, mesmo quando o Google está mais perto.
  - Prova: `./mvnw test -Dtest=LocalRelevanceComparatorTest,DiscoverPlacesServiceTest,LocalFirstRankingHttpPostgresTest`

- [ ] C2: `is_local` continua false sem curadoria. Origem OSM/FSQ/Cadastur **não** marca `isLocal=true`. Lugar com `is_local=true` continua no primeiro grupo.
  - Prova: `./mvnw test -Dtest=LocalFirstRankingHttpPostgresTest,CurationServiceTest,LocalRelevanceComparatorTest`

- [ ] C3: Lugar só-Google com categoria e `is_chain=false` não ganha LocalScore persistível. `hidden` e `value` ficam 0. O recompute limpa `local_score` antigo desse lugar.
  - Prova: `./mvnw test -Dtest=LocalPlaceSignalsTest,LocalScoreCalculatorTest,LocalScoreRecomputeJobTest,LocalFirstRankingHttpPostgresTest`

- [ ] C4: Lugar da base própria com categoria e sem rede continua com `hidden`/`value` 1. Rede (`is_chain=true` **ou** detector de nome) zera `hidden`/`value` e desce no ranking do discover em relação a um independente do mesmo grupo.
  - Prova: `./mvnw test -Dtest=LocalPlaceSignalsTest,LocalRelevanceComparatorTest,LocalFirstRankingHttpPostgresTest`

- [ ] C5: “Méqui 1000” / “McDonald's” / “Hard Rock Cafe” descem no discover mesmo com `is_chain=false` gravado. O detector não persiste `is_chain` e não depende de destino.
  - Prova: `./mvnw test -Dtest=ChainPlaceDetectorTest,LocalFirstRankingHttpPostgresTest`

- [ ] C6: Atração, mirante, museu ou parque temático não local entra no grupo de observação do discover (`inObservation=true` na resposta) e fica depois dos demais, mesmo sem linha em `tourist_hotspot` e mesmo sem o job de recompute ter rodado.
  - Prova: `./mvnw test -Dtest=VisitPlacePolicyTest,LocalRelevanceComparatorTest,LocalFirstRankingHttpPostgresTest`

- [ ] C7: Sem `placeType`, discover e nearby não devolvem lodging/hotel/motel, banco, escola, tribunal/fórum, loja de departamento nem `locality`/cidade. Restaurante, café, bar e atração continuam elegíveis.
  - Prova: `./mvnw test -Dtest=VisitPlacePolicyTest,LocalFirstRankingHttpPostgresTest,NearbyVisitFilterHttpPostgresTest`

- [ ] C8: A própria cidade (“Gramado”, “Canela”, “São Paulo”, “Porto Alegre”) não entra no discover nem no nearby quando o tipo ou o nome denunciam `locality`/cidade.
  - Prova: `./mvnw test -Dtest=VisitPlacePolicyTest,LocalFirstRankingHttpPostgresTest,NearbyVisitFilterHttpPostgresTest`

- [ ] C9: Discover continua com raio default 10 km, distância como filtro duro, fallback Google só com página incompleta, falha/quota → 200 com o banco. Nearby V1 continua raio default 5 km, ordem por distância e token 400.
  - Prova: `./mvnw test -Dtest=DiscoverPlacesServiceTest,DiscoverHttpPostgresTest,NearbyV2V1HttpPostgresTest,NearbyVisitFilterHttpPostgresTest,GoogleFallbackServiceTest`

- [ ] C10: Ranking do discover não depende de `local_score`/`em_observacao` já gravados: com esses campos nulos/false, a ordem e o `inObservation` da resposta ainda cumprem C1, C4 e C6.
  - Prova: `./mvnw test -Dtest=LocalFirstRankingHttpPostgresTest`

- [ ] C11: Nenhuma migration V1–V46 é editada. Este plano não exige V47. Se a implementação criar migration, o nome é `V47__<desc>.sql`, sem segredo, e será renumerada no merge.
  - Prova: `git diff --name-only origin/develop...HEAD` sem `V1`–`V46`; se houver migration nova, o arquivo é `V47__*.sql` e não contém senha nem token

- [ ] C12: Testes da issue rodam contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde. `ArchitectureFitnessTest` verde.
  - Prova: `./mvnw test -Dtest=ArchitectureFitnessTest,LocalFirstRankingHttpPostgresTest,NearbyVisitFilterHttpPostgresTest && ./mvnw clean verify`

- [ ] C13: Código novo ou editado não traz comentário nem javadoc de comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
  - Prova: inspeção dos arquivos do Landing; `wc -l` em cada arquivo Java/SQL/YAML tocado ≤ 1000

- [ ] C14: Este trabalho não configura dados abertos, não liga jobs, não altera o comparador de distância do nearby, não resolve dedup nem o registro suspeito da busca.
  - Prova: `git diff --name-only origin/develop...HEAD` sem adapters de ingestão, sem `SearchPlaces*`, sem mudança do comparador de distância em `GetNearbyPlacesService`; `NearbyVisitFilterHttpPostgresTest` afirma ordem por distância no nearby

## Lean-checks do plano

- Criteria 1–14 têm C1–C14.
- Decisões D1–D9 estão fechadas no Problem, Flow, Impact, Surface, Landing, Criteria e em Decisões acordadas.
- Não há lista de decisão em aberto.
- D1 mantém `is_local` só por curador e usa proveniência de base própria na ordem.
- D2 deixa a ordem por distância do nearby para a #82 e aplica só o filtro de visita/cidade.
- D3 exige ranking ao vivo no discover, sem esperar o job.
- D5 rebaixa rede por `is_chain` ou token global de nome, sem gravar `is_chain`.
- D6 manda atração não local para observação, sem lista manual de hotspot.
- Landing cita `VisitPlacePolicy`, `ChainPlaceDetector`, discover ao vivo, filtro no nearby antes de `normalizePlace`, e ITs Postgres.
- Sobreposição com #81, #82, #95 e #97 está no plano.
- Gates: Postgres real + Flyway, `./mvnw clean verify`, sem comentário/javadoc de comportamento, teto de 1000 linhas, sem segredo, V1–V46 intactas.

## Handoff

- Plano: specs/80-local-first-ranking/plan.md
- Landing: `VisitPlacePolicy`, `ChainPlaceDetector`, `LocalPlaceSignals`, `LocalRelevanceComparator`, `DiscoverPlacesService`, `GoogleFallbackService`, `GetNearbyPlacesService` (só filtro), `LocalScoreRecomputeJob` se a assinatura de sinais mudar, `application.yaml` (tokens), ITs `LocalFirstRankingHttpPostgresTest` e `NearbyVisitFilterHttpPostgresTest`
- Fora de escopo: base própria e jobs (#81), ordem local-first do nearby (#82), dedup (#95), busca e registro suspeito (#97), first-party, lista manual de hotspot, curador gravando `is_chain`
- Verificador: `/speckit.verify` numa sessão que não implementou este código
- Implementação: sessão seguinte; esta sessão só fecha o plano e os checks
