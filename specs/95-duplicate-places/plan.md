# Deduplicar nomes em idiomas diferentes no mesmo endereço (Issue #95)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #95 (QA 31/12/2026 contra produção, `develop` @ `6fcf079`) + spec `specs/67-v2-nearby-local-first/` (dedup / resolução de entidades).
> Branch: `fix/95-duplicate-places`. Slug: `specs/95-duplicate-places/plan.md`.
> Feedforward: Work Item `ISSUE-95` e sessão `2026-12-31-issue-95-lean-plan`. Parent: `ISSUE-67` (V2 nearby local-first, mergeada). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo: #80–#99. Sobreposição principal: #80 (ranking local-first no discover/nearby). Este plano não altera ordem, LocalScore nem contrato de ranking.
> Lean-checks independente em `0d95df1`: fecha falso merge no mesmo número, CEP vs porta, cura limitada na subida (Render free), `resolveIncoming`, busca que ainda lê absorvido, update do par `place_dedup_candidate` e prova Failsafe `*IT`.

## Problem

Quem sofre: quem percorre `GET /v1/places/discover` (e as outras listas públicas). Em Gramado, o mesmo ponto aparece duas vezes: **28º** `"Fonte do Amor Eterno"` (id 3) e **36º** `"Eternal Love Fountain"` (id 33), ambos em `Av. Borges de Medeiros, 2659`.

Causa no código atual (`EntityResolutionService.score`): o score é `0,50·similaridade de nome + 0,35·distância + 0,15·categoria`. `PlaceNameNormalizer.similarity` usa Levenshtein sobre a chave normalizada. Para esse par a similaridade de nome fica em ~0,19. Com coordenadas próximas (distância = 1) e categoria igual, o score fica ~0,60, abaixo de `review-min` 0,65, e o par cai em `SEPARATE`. `OwnBasePlaceMatcher` só casa nome normalizado idêntico numa caixa de 50 m e ainda ignora linha `origin = GOOGLE`, então o fallback do Google grava um segundo `google_place_id` em vez de atualizar o sobrevivente. `persistPair` também ignora par já gravado: um `KEPT_SEPARATE` automático antigo nunca é reavaliado. `Place.toNearbyPlace` não preenche `category`; a linha Google costuma trazer só `google_types`, quase sempre com `establishment` e `point_of_interest`. A semente V21 grava endereço com porta e CEP (`…, 2659 - …, 95670-000`) e `category`/`google_types` vazios. `address` é `varchar(100)` e `PlaceRowDefaults` corta em 100. `SearchPlacesService` lê `findByNameContainingIgnoreCase`, que não filtra `merged_into_id`.

Verdade desejada: cada lugar físico aparece uma vez nas listas públicas. A regra é genérica (rua + número de porta, não CEP + proximidade + categoria/`google_types` específicos compatíveis), vale para qualquer destino e qualquer par de idiomas, e cura as duplicatas já gravadas sem ação manual por lugar. Dois negócios distintos no mesmo número (loja e restaurante, tipos específicos disjuntos) permanecem separados. O fluxo de admin continua disponível para revisão, mas não é o caminho desta correção.

## Flow

1. Cliente chama `GET /api/registration/v1/places/discover?latitude&longitude` (repro da issue: `-29.3746,-50.8764`). Contrato HTTP permanece 200 / 204 / 400 / 422.
2. `DiscoverPlacesService` lê a base publicada (`merged_into_id IS NULL`, exclusões duras). Página incompleta dispara `GoogleFallbackService`, que persiste via `PlacePersistService.upsertPreservingOrigin`.
3. `findExisting` continua: id interno → `google_place_id` → vínculo Google → `OwnBasePlaceMatcher` por nome. Se ainda vazio, o matcher novo de endereço publicado procura linha publicada, não absorvida, até `address-exact-match-meters` (150 m), com a mesma rua (conjuntos iguais de tokens nucleares; núcleo igual casa mesmo sem tipo de logradouro nos dois lados; tipo igual só quando os dois trazem) e o mesmo número de porta, e categoria/`google_types` específicos compatíveis. Com tipo específico em pelo menos um lado o teto é 150 m; só com categoria o teto é `address-match-meters` (50 m). Casa inclusive linha `GOOGLE`. Não copia o veto `linkedToDifferentGoogle` do matcher por nome: o par da issue tem dois `google_place_id`. Entre várias, fica a mais próxima e, em empate, o menor id. Segue `merged_into_id` até o sobrevivente publicado. Ignora `PENDING_REVIEW`.
4. Upsert no sobrevivente **não troca o nome gravado** quando o casamento foi por endereço e os nomes normalizados diferem. Preenche endereço/foto/`google_types` vazios como hoje. Não cria segunda linha. Não troca `google_place_id` já gravado por outro diferente; o id novo vira vínculo `place_source_link` se ainda não existir.
5. `saveIfAbsent` (nearby V1 / busca) usa o mesmo `findExisting` antes de inserir. Se casar, não insere; não troca o nome gravado.
6. Curadoria usa o matcher de endereço no `findExisting` próprio (`CurationService` não chama `PlacePersistService.findExisting`). Ingestão aberta continua criando e chamando `resolveIncoming`. `resolveIncoming` aplica a regra de endereço a **cada** vizinho resolvível: um vizinho com nome mais parecido não impede o merge do par de endereço. Sem isso o fallback e a ingestão recriam o par depois do boot, com jobs desligados.
7. `EntityResolutionJob` / `resolveOutstanding` pontua o par. Se a regra de endereço fecha, o score efetivo é pelo menos `voy.places.dedup.auto-merge` (0,85) e o par funde: menor id sobrevive, vínculos passam ao sobrevivente, `google_place_id` move como hoje, mapeamento Tripadvisor idem. Sem a regra de endereço, a fórmula nome/distância/categoria e as faixas 0,85 / 0,65 permanecem.
8. Par já gravado como `KEPT_SEPARATE` com `resolved_by` nulo é reavaliado. O update grava a linha existente pelo `id`; `candidate()` hoje omite `id` e um `save` novo quebraria `uq_place_dedup_pair`. `KEEP_SEPARATE` de admin (`resolved_by` preenchido), `PENDING_REVIEW` e `MERGED` não são reabertos.
9. Depois de `ApplicationReadyEvent`, `DedupHealOnStartup` dispara a cura **uma vez, em outra thread**, mesmo com `VOY_JOBS_ENABLED=false`. Não usa `ApplicationRunner` bloqueante: o health do Render (`/api/registration/actuator/portal-admin/health`) precisa responder na subida e no wake do free (512 MB, 0,15 CPU, spin-down ~15 min). A cura **não** chama o `resolveOutstanding` completo (cada lugar consulta a caixa de 500 m). Percorre só pares publicados a ≤ `address-exact-match-meters` cuja regra de endereço fecha, inclusive `KEPT_SEPARATE` automático. Default de `voy.places.dedup.heal-on-startup` = true. Testes desligam, salvo o IT desta cura. Falha registra log e não derruba o processo.
10. Listas `/discover`, `/v1/places` e `/recommendations` já ocultam `merged_into_id`. A busca por nome ainda não: `findByNameContainingIgnoreCase` passa a filtrar `merged_into_id IS NULL`. Depois da fusão, o discover de Gramado devolve um único item para esse ponto, e a busca pelo nome absorvido não devolve a linha fundida. A posição 28/36 da issue não é critério: o ranking local-first é da #80.

Erro: falha do heal registra log e não impede o boot nem o health. Par inválido no admin continua 404/409. Esta issue não muda o 400 vs 422 do dedup (#89).

## Impact

**Muda**

- Score de dedup passa a fundir nomes distintos quando rua, número de porta, o teto de distância da evidência (150 m com tipo específico em pelo menos um lado, 50 m só com categoria) e categoria/`google_types` específicos compatíveis fecham.
- Fallback, upsert, `saveIfAbsent`, ingestão e curadoria deixam de criar segunda linha nesse caso.
- Pares `KEPT_SEPARATE` automáticos são reavaliados.
- Subida da aplicação cura duplicatas já publicadas, sem job noturno, sem admin e sem bloquear o health.
- Busca por nome deixa de devolver linha com `merged_into_id`.

**Não muda**

- Contrato HTTP de discover, nearby, search, recommendations e `POST /v1/admin/places/dedup/{id}/resolve`.
- Faixas 0,85 / 0,65 e pesos 0,50 / 0,35 / 0,15 quando a regra de endereço não se aplica.
- Ranking, LocalScore, exclusões duras, raio, paginação, TTL do Google.
- `OwnBasePlaceMatcher` por nome idêntico (caixa 50 m, ignora `GOOGLE`) permanece; o matcher de endereço é um passo seguinte.
- Schema: V1–V46 intactas. Esta issue não adiciona migration.
- Nenhuma lista, seed ou `if` por Gramado, Canela, id 3, id 33 ou pelo nome da fonte.
- `resolveOutstanding` do job noturno continua o pareamento de 500 m; a cura de subida não o substitui quando os jobs estão ligados.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `EntityResolutionService` | **Editar** — score efetivo, `resolveIncoming` por regra de endereço, reavaliação de `KEPT_SEPARATE` automático com update pelo `id` |
| `PlaceNameNormalizer` | **Reuso** — nome; endereço não entra aqui |
| `PlaceAddressNormalizer` | **Criar** em `domain` — dobra, abreviação de logradouro, número de porta obrigatório, CEP ignorado, núcleo igual mesmo sem tipo de logradouro nos dois lados, tipo igual só quando os dois trazem, complemento (`sala`/`loja`/`apto`/`bloco`) quando os dois lados trazem valor |
| `PublishedPlaceAddressMatcher` | **Criar** em `domain` — candidatos publicados até 150 m, inclusive `GOOGLE`; o teto efetivo segue a evidência (50 m só com categoria) |
| `OwnBasePlaceMatcher` | **Reuso** — casamento por nome da base própria |
| `PlacePersistService` (`findExisting`, `upsertPreservingOrigin`, `saveIfAbsent`) | **Editar** |
| `CurationService` | **Editar** o `findExisting` próprio, via matcher compartilhado |
| `OpenDataIngestionService` | **Reuso** se `resolveIncoming` passar a fundir o par de endereço; editar só se o matcher continuar inalcançável |
| `DedupCandidateRepository` / JPA / Relational | **Editar** — update do par existente pelo `id` |
| `PlaceJpaRepository.findByNameContainingIgnoreCase` | **Editar** — `merged_into_id IS NULL` |
| `HardExclusionPolicy` / queries `merged_into_id IS NULL` | **Reuso** nas listas que já filtram |
| `GoogleFallbackService` | **Reuso** — já chama `upsertPreservingOrigin` |
| `EntityResolutionJob` | **Reuso** |
| `DedupHealOnStartup` | **Criar** (`ApplicationReadyEvent` + execução assíncrona, ao lado de `AdminBootstrap`) |
| `PlaceDedupResolveService` / controller admin | **Intocado** |
| Flyway | **Nenhuma** migration nova |
| `SearchPlacesService` | **Reuso** se a query de nome já ocultar absorvido |

Busca de reuso: não há normalizador de endereço; `SponsorKeyNormalizer` está em `infrastructure` e o domain não pode usá-lo. `GoogleFallbackTypes` já lista tipos específicos; tipos genéricos do Google ficam de fora da sobreposição. Não criar dicionário PT/EN nem chamada de tradução.

## Surface

`nenhum` contrato novo. Discover, nearby, search e recommendations seguem o JSON atual. Depois da cura, o mesmo `placeId` / nome sobrevivente aparece uma vez. Admin dedup permanece `POST /v1/admin/places/dedup/{id}/resolve` com `MERGE` / `KEEP_SEPARATE`.

Propriedades novas em `voy.places.dedup.*`:

- `address-match-meters=50`
- `address-exact-match-meters=150`
- `heal-on-startup=true`

i18n: nenhuma chave nova.

## Landing

**domain**

- `service/PlaceAddressNormalizer.java` (novo)
- `service/AddressDedupRule.java` (novo)
- `service/PublishedPlaceAddressMatcher.java` (novo)
- `service/PublishedPlaceFinder.java` (novo)
- `service/EntityResolutionService.java`
- `service/PlacePersistService.java`
- `service/CurationService.java`
- `service/OpenDataIngestionService.java` (só se `resolveIncoming` ainda não fundir o par de endereço)
- `repository/PlaceRepository.java` — default de candidatos publicados na caixa, se o matcher não reusar `findResolvablePlacesWithoutPhotosNear` + filtro
- `repository/DedupCandidateRepository.java` — update do par existente

**infrastructure**

- `repository/jpa/PlaceJpaRepository.java` — candidatos publicados se a query nova for necessária; `findByNameContainingIgnoreCase` com `mergedIntoId IS NULL`
- `repository/relational/RelationalPlaceRepository.java` — só se a query nova for necessária
- `repository/jpa/DedupCandidateJpaRepository.java` / `relational/RelationalDedupCandidateRepository.java` — update pelo id
- `config/DedupHealOnStartup.java` (novo)
- `resources/application.yaml` — `address-match-meters`, `address-exact-match-meters`, `heal-on-startup`
- `src/test/resources/application.yaml` — `heal-on-startup: false`

**application**

- nenhum controller novo

**migration**

- nenhuma. Não editar V1–V46. Não criar V47.

**testes** (Postgres real + Flyway, `IT_DATASOURCE_*`; H2, memória e Mockito sozinhos não fecham)

- `PlaceAddressNormalizerTest` — `Av.` / `Avenida`, número de porta, CEP `95670-000` não é porta, endereço sem número não casa, ruas diferentes com o mesmo número não casam, `sala 2` vs `sala 5` não casa, núcleo igual sem tipo de logradouro (`Borges de Medeiros, 2659`) casa, núcleo só com cidade não casa
- `EntityResolutionServiceTest` — par PT/EN no mesmo endereço e ≤ 50 m cai em `AUTO_MERGE`; semente sem tipo e gêmeo com tipo específico a ~96 m fundem; nomes distintos sem número, só com categoria a ~96 m, ou além de 150 m não sobem de faixa só pelo endereço; tipos genéricos sozinhos não fecham overlap; tipos específicos disjuntos no mesmo número não fundem; faixas 0,85 / 0,65 intactas no caso de nome igual
- `PublishedPlaceAddressMatcherTest` — casa `GOOGLE` publicado; ignora absorvido e `PENDING_REVIEW`; empate pelo menor id; semente sem tipo casa gêmeo com tipo específico a ~96 m; só categoria a ~96 m não casa
- `PlacePersistServiceTest` — upsert e `saveIfAbsent` não inserem a segunda linha; nome gravado permanece; o mesmo vale a ~96 m com tipo específico em um lado; só categoria a ~96 m insere
- `CurationServiceTest` — indicação com nome em outro idioma no mesmo endereço vincula, inclusive semente sem tipo e gêmeo com tipo específico a ~96 m
- `EntityResolutionFlowTest` — job funde o par; `resolveIncoming` funde o par de endereço mesmo com outro vizinho de nome mais parecido; `KEPT_SEPARATE` automático é reavaliado; `KEEP_SEPARATE` de admin permanece
- IT Postgres Failsafe: `DuplicatePlacesDedupIT` — schema Flyway até V46; insere o par genérico (nomes distintos, mesmo endereço com número, ≤ 50 m); `resolveOutstanding` funde; discover HTTP no ponto da issue não devolve os dois nomes; categorias ou tipos específicos distintos no mesmo número não fundem; upsert não insere segunda linha, inclusive semente sem tipo e gêmeo com tipo específico a ~96 m; só categoria a ~96 m insere; curadoria vincula o gêmeo a ~96 m; `KEPT_SEPARATE` automático reabre; heal-on-startup no IT dedicado, com `voy.jobs.enabled=false`, espera a fusão assíncrona; busca pelo nome absorvido não devolve a linha fundida
- `DiscoverHttpPostgresTest` permanece intocado (`wc -l` = 923; teto 1000)
- `ArchitectureFitnessTest`
- `./mvnw clean verify` verde

**fora do Landing**

- Ranking local-first (#80, #82), jobs/base própria vazia (#81), fotos (#98), seed de teste (#96), nome `varchar(50)` (#91)
- 400 vs 422 do dedup (#89), 401 vs 422 (#88)
- Dicionário de tradução, Wikidata, PostGIS
- Merge manual dos ids 3 e 33
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Edição de V1–V46
- Aumentar `DiscoverHttpPostgresTest`

## Criteria

1. Dois lugares publicados com nomes normalizados diferentes, mesma rua (conjuntos iguais de tokens nucleares depois de normalizar o tipo Av./Avenida/Rua/Estr./Estrada e os títulos Dr./Doutor, Profa./Professora, São/S., e descartar só conectores), mesmo número de porta e categoria/`google_types` específicos compatíveis recebem score efetivo ≥ 0,85 e `EntityResolutionService.decide` devolve `AUTO_MERGE`. Núcleo igual casa mesmo quando nenhum lado traz tipo de logradouro; tipo igual só é exigido quando os dois trazem. Com tipo específico em pelo menos um lado a distância máxima é `address-exact-match-meters` (150 m). Sem tipo específico, só categoria, o teto permanece `address-match-meters` (50 m). Tokens curtos e títulos normalizados permanecem na identidade da rua.
2. A regra vale para qualquer par de nomes (PT/EN é o exemplo da issue, não um caso especial) e para qualquer destino. Nenhum código de produção cita Gramado, Canela, `"Fonte do Amor Eterno"`, `"Eternal Love Fountain"`, id 3 ou id 33.
3. Endereço sem número de porta, número de porta diferente, CEP tratado como porta, ruas diferentes com o mesmo número, `São Pedro`/`Dom Pedro` contra `Pedro`, tipos de logradouro diferentes nos dois lados, núcleo só com nome de cidade, distância acima do teto da evidência (50 m sem tipo específico, 150 m com tipo específico compatível), complemento diferente nos dois lados, ou categorias/`google_types` específicos preenchidos e incompatíveis **não** disparam a regra de endereço. A fórmula nome/distância/categoria e as faixas 0,85 / 0,65 continuam nesses pares. Tipos genéricos (`establishment`, `point_of_interest`, `premise`, `geocode`, `political`, `route`, `street_address`, `plus_code`, `subpremise`, `neighborhood`, `locality`) não contam como overlap.
4. `resolveOutstanding` / `EntityResolutionJob` funde o par: menor id sobrevive, o outro recebe `merged_into_id`, vínculos e `google_place_id` seguem a fusão já existente. `resolveIncoming` funde o par de endereço mesmo quando outro vizinho tem score de nome maior.
5. `GET /v1/places/discover` (e nearby / recommendations, que já ocultam absorvido) devolve um único item para o par curado. A busca por nome não devolve a linha com `merged_into_id`. O teste não exige as posições 28 e 36.
6. Fallback / `upsertPreservingOrigin` / `saveIfAbsent` com nome em outro idioma, mesmo endereço e dentro do teto de distância da evidência atualizam o sobrevivente e não inserem linha nova. O nome gravado permanece quando o casamento foi por endereço.
7. Curadoria com nome em outro idioma no mesmo endereço vincula ao lugar existente e não cria linha `CURATOR` duplicada.
8. Par `KEPT_SEPARATE` com `resolved_by` nulo é reavaliado e pode fundir. O update usa o `id` já gravado. Par com `resolved_by` preenchido (`KEEP_SEPARATE` de admin) permanece separado.
9. Depois do ready, com `heal-on-startup=true` e `voy.jobs.enabled=false`, a cura assíncrona funde duplicatas já gravadas que fecham a regra de endereço. O health pode responder antes do fim da cura. A cura não dispara o pareamento completo de 500 m. Testes padrão deixam o heal desligado.
10. Categoria em branco de um lado ainda permite a regra se o outro lado tiver categoria ou tipo específico e o endereço com número e a distância fecharem. O par da issue fecha assim: a semente V21 está em `-29.37855, -50.8744` sem categoria/`google_types`; o gêmeo Google persiste a geometry `-29.3794017, -50.8742479` (~96 m) e traz `tourist_attraction`. Esse par usa o teto de 150 m. Tipos genéricos nunca contam como sinal. Se os dois tiverem tipos específicos, exige pelo menos um tipo específico em comum. Os dois lados sem categoria e sem tipo específico **não** fundem só pelo endereço. Não há exceção para semente em branco.
11. Testes de unidade da regra e ITs contra Postgres migrado pelo Flyway até V46 cobrem fusão, discover HTTP, upsert, cura, falso merge no mesmo número e busca sem absorvido. Mockito ou H2 sozinhos não fecham o critério. A classe de IT termina em `IT` e roda no Failsafe.
12. Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
14. `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` verde.

## Fora de escopo

- Ranking local-first e LocalScore (#80, #82).
- Ligar jobs / popular OSM-FSQ-Cadastur (#81).
- Dedup 400 vs 422 (#89).
- Resolver a duplicata só pelo admin.
- Tradução automática ou dicionário bilíngue.
- App mobile, UI de curadoria, pull request, merge, comentário em issue.
- Dois estabelecimentos do **mesmo** tipo específico no mesmo número e ≤ 50 m (praça de alimentação): risco residual; admin `KEEP_SEPARATE` permanece o escape.

## Sobreposição com as irmãs #80–#99

| Issue | Relação |
| --- | --- |
| #80 | Discover/nearby saem por distância; esta issue só tira a linha absorvida. Não mudar comparador nem LocalScore. Teste de #95 afirma unicidade, não ordem. |
| #81 | Jobs desligados em produção. Por isso a cura na subida não depende de `VOY_JOBS_ENABLED`. |
| #82 | Nearby V1: `saveIfAbsent` passa a reusar `findExisting`; ranking do nearby fica com a #82. |
| #89 | Contrato HTTP do admin dedup permanece o de `develop`. |
| #91 | `address` continua `varchar(100)` neste plano. O normalizador lê o texto já cortado. |
| #96 | Seed de teste nas recomendações; fora daqui. |
| #97 | Possível duplicata por nome quase igual na busca; a normalização de nome já cobre maiúsculas. Esta issue só oculta absorvido na busca por nome, sem tratar registro fantasma. |
| #93, #94, #98, #83–#88, #90, #92, #99 | Sem toque neste Landing. |

Antes de implementar, rebase em `develop` se outra irmã já tiver mergeado arquivos do Landing (`PlacePersistService`, `EntityResolutionService`, `PlaceJpaRepository`, `application.yaml`, ITs de discover).

## Decisões acordadas

Marlon pediu execução autônoma. Cada ponto aberto lista opções; a recomendação foi adotada. O lean-checks independente em `0d95df1` manteve D1–D9 e acrescentou D10–D12.

### D1 — Sinal para nomes em idiomas diferentes

- A: Dicionário PT/EN ou tradução automática.
- B: Mesma rua + mesmo número de porta + distância ≤ 50 m + categoria/`google_types` específicos compatíveis ⇒ `AUTO_MERGE`, mesmo com similaridade de nome baixa.
- C: Endereço + coordenadas só mandam o par para `PENDING_REVIEW`.

**Adotada: B.** C exige trabalho manual por lugar. A não cobre o próximo idioma nem o próximo destino.

### D2 — Categoria e `google_types`

- A: Exigir categoria normalizada igual.
- B: Compatível se as categorias forem iguais, ou se pelo menos uma estiver em branco; se os dois tiverem tipos específicos, exigir um tipo específico em comum; tipos genéricos não contam; categorias preenchidas e diferentes nunca fundem só pelo endereço; os dois lados sem categoria e sem tipo específico não fundem só pelo endereço.
- C: Ignorar categoria.

**Adotada: B.** Linhas Google da V1 muitas vezes não têm `category`. A semente V21 também não tem `google_types`. Overlap em `establishment` / `point_of_interest` fundiria loja e restaurante no mesmo número. C fundiria hotel e restaurante no mesmo número.

### D3 — Normalização de endereço

- A: Igualdade exata da string gravada.
- B: Dobrar caixa/acento/pontuação, expandir `av`/`avenida` e `r`/`rua`, exigir o mesmo número de porta (CEP `#####-###` não é porta), conjuntos iguais de tokens nucleares da rua (casa mesmo sem tipo de logradouro nos dois lados; tipo igual só quando os dois trazem), e complemento diferente (`sala`/`loja`/`apto`/`bloco`) impede o casamento.
- C: Só geohash, sem endereço.

**Adotada: B.** O Google grava `vicinity` / `formattedAddress` com grafias diferentes. Sem número de porta, a regra de endereço não fecha. Sem ignorar CEP, `2659` e `95670-000` no mesmo logradouro viram falso positivo ou falso negativo.

### D4 — Pares `KEPT_SEPARATE` já gravados

- A: Nunca reavaliar par existente (`persistPair` atual).
- B: Reavaliar só `KEPT_SEPARATE` com `resolved_by` nulo, atualizando a linha pelo `id`.
- C: Reavaliar todo `KEPT_SEPARATE`, inclusive decisão de admin.

**Adotada: B.** `resolved_by` já distingue cura automática de `KEEP_SEPARATE` humano. Sem migration. Sem o `id`, o unique do par falha.

### D5 — Curar duplicatas já em produção

- A: Só o `EntityResolutionJob` noturno.
- B: Cura assíncrona depois do ready (`heal-on-startup`, default true), independente de `VOY_JOBS_ENABLED`, só pares da regra de endereço.
- C: Admin `MERGE` dos ids 3 e 33.
- D: `ApplicationRunner` chamando `resolveOutstanding` completo (pareamento 500 m) na subida.

**Adotada: B.** A depende de jobs que o QA (#81) indica desligados. C viola o princípio de zero trabalho manual por destino. D bloqueia o ready/health e no free do Render (512 MB, 0,15 CPU, wake a cada spin-down) refaz N consultas de 500 m. Testes deixam o heal desligado, salvo o IT da cura.

### D6 — Casamento na persistência

- A: Só o job, depois do insert.
- B: Depois do matcher por nome, um matcher de endereço em linhas publicadas (incluindo `GOOGLE`) no `findExisting`; upsert preserva o nome gravado quando os nomes diferem. `resolveIncoming` funde o vizinho que fecha a regra de endereço, não só o maior score de nome.
- C: Fazer `OwnBasePlaceMatcher` deixar de ignorar `GOOGLE` e casar só por nome.

**Adotada: B.** Sem isso o fallback recria o par a cada página incompleta. C quebraria o contrato da #67 (base própria primeiro, nome idêntico). Só o maior score de nome em `resolveIncoming` deixaria o par PT/EN vivo até o próximo boot.

### D7 — Schema

- A: Só código; vizinhança de 500 m / 50 m já carregada em Java.
- B: V47 com coluna `address_key`.
- C: V47 que funde ids fixos.

**Adotada: A.** Não há mudança de schema. C é o one-off proibido.

### D8 — Nome do sobrevivente

- A: Manter o nome do menor id (fusão atual); upsert por endereço não sobrescreve o nome.
- B: Preferir português ou o nome mais longo.
- C: Preferir `Accept-Language`.

**Adotada: A.** Genérico e já implementado na fusão. B/C introduzem preferência de idioma.

### D9 — Distância da regra de endereço

- A: Reusar o corte de 30 m em que o sinal de distância já vale 1.
- B: 50 m, o mesmo raio do matcher da base própria.
- C: 500 m, o raio de vizinhança do job.

**Adotada: B, com teto extra.** 50 m permanece para evidência fraca (só categoria). Rua e porta iguais com tipo específico compatível usam 150 m, configurável, porque o pino Google e a semente do mesmo número podem ficar a ~96 m. 500 m fundiria vizinhos da mesma avenida.

### D10 — Mesmo prédio, negócios diferentes

- A: Endereço + 50 m bastam.
- B: Exigir tipos específicos compatíveis; genéricos fora; categorias diferentes bloqueiam; IT com dois tipos específicos disjuntos no mesmo número.
- C: Mandar todo mesmo-número com nomes diferentes para `PENDING_REVIEW`.

**Adotada: B.** A funde negócios distintos. C reabre trabalho manual por lugar.

### D11 — Busca e linha absorvida

- A: Deixar a busca como está; o critério 5 falava só do discover.
- B: Filtrar `merged_into_id IS NULL` em `findByNameContainingIgnoreCase`.

**Adotada: B.** Sem isso a busca pelo nome em inglês ainda devolve a linha fundida. Não muda ranking da busca (#94) nem o registro fantasma (#97).

### D12 — Nome da prova Postgres

- A: `DuplicatePlacesDedupPostgresTest` no Failsafe.
- B: `DuplicatePlacesDedupIT` no Failsafe (`*IT` é o include padrão do Failsafe 2.22.2 deste `pom.xml`).
- C: `DuplicatePlacesDedupPostgresTest` no Surefire, como os `*PostgresTest` da #67.

**Adotada: B.** O plano anterior citava Failsafe com classe `*Test`; o Failsafe não inclui `*Test` e `failIfNoTests` padrão não falha. C também provaria, mas o `checks.md` já apontava Failsafe.

## Próximo passo

Implementação numa janela nova: `/speckit.lean-checks` lê `specs/95-duplicate-places/plan.md` e `checks.md`. Esta conversa não implementa código de produção.
