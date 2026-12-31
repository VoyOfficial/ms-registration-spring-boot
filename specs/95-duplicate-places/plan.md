# Deduplicar nomes em idiomas diferentes no mesmo endereço (Issue #95)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #95 (QA 31/12/2026 contra produção, `develop` @ `6fcf079`) + spec `specs/67-v2-nearby-local-first/` (dedup / resolução de entidades).
> Branch: `fix/95-duplicate-places`. Slug: `specs/95-duplicate-places/plan.md`.
> Feedforward: Work Item `ISSUE-95` e sessão desta issue não existiam. Parent: `ISSUE-67` (V2 nearby local-first, mergeada). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo: #80–#99. Sobreposição principal: #80 (ranking local-first no discover/nearby). Este plano não altera ordem, LocalScore nem contrato de ranking.

## Problem

Quem sofre: quem percorre `GET /v1/places/discover` (e as outras listas públicas). Em Gramado, o mesmo ponto aparece duas vezes: **28º** `"Fonte do Amor Eterno"` (id 3) e **36º** `"Eternal Love Fountain"` (id 33), ambos em `Av. Borges de Medeiros, 2659`.

Causa no código atual (`EntityResolutionService.score`): o score é `0,50·similaridade de nome + 0,35·distância + 0,15·categoria`. `PlaceNameNormalizer.similarity` usa Levenshtein sobre a chave normalizada. Para esse par a similaridade de nome fica em ~0,19. Com coordenadas próximas (distância = 1) e categoria igual, o score fica ~0,60, abaixo de `review-min` 0,65, e o par cai em `SEPARATE`. `OwnBasePlaceMatcher` só casa nome normalizado idêntico numa caixa de 50 m e ainda ignora linha `origin = GOOGLE`, então o fallback do Google grava um segundo `google_place_id` em vez de atualizar o sobrevivente. `persistPair` também ignora par já gravado: um `KEPT_SEPARATE` automático antigo nunca é reavaliado.

Verdade desejada: cada lugar físico aparece uma vez nas listas públicas. A regra é genérica (endereço com número + proximidade + categoria/`google_types` compatíveis), vale para qualquer destino e qualquer par de idiomas, e cura as duplicatas já gravadas sem ação manual por lugar. O fluxo de admin continua disponível para revisão, mas não é o caminho desta correção.

## Flow

1. Cliente chama `GET /api/registration/v1/places/discover?latitude&longitude` (repro da issue: `-29.3746,-50.8764`). Contrato HTTP permanece 200 / 204 / 400 / 422.
2. `DiscoverPlacesService` lê a base publicada (`merged_into_id IS NULL`, exclusões duras). Página incompleta dispara `GoogleFallbackService`, que persiste via `PlacePersistService.upsertPreservingOrigin`.
3. `findExisting` continua: id interno → `google_place_id` → vínculo Google → `OwnBasePlaceMatcher` por nome. Se ainda vazio, o matcher novo de endereço publicado procura linha publicada, não absorvida, a ≤ 50 m, com o mesmo endereço normalizado (rua + número) e categoria/`google_types` compatíveis. Casa inclusive linha `GOOGLE`. Entre várias, fica a mais próxima e, em empate, o menor id. Segue `merged_into_id` até o sobrevivente publicado.
4. Upsert no sobrevivente **não troca o nome gravado** quando o casamento foi por endereço e os nomes normalizados diferem. Preenche endereço/foto/`google_types` vazios como hoje. Não cria segunda linha. Não troca `google_place_id` já gravado por outro diferente; o id novo vira vínculo `place_source_link` se ainda não existir.
5. `saveIfAbsent` (nearby V1 / busca) usa o mesmo `findExisting` antes de inserir, para o caminho V1 não recriar o par.
6. Ingestão aberta e curadoria: `resolveIncoming` e o matcher de endereço usam a mesma regra. Nome em outro idioma no mesmo endereço vincula ao lugar existente.
7. `EntityResolutionJob` / `resolveOutstanding` pontua o par. Se a regra de endereço fecha, o score efetivo é pelo menos `voy.places.dedup.auto-merge` (0,85) e o par funde: menor id sobrevive, vínculos passam ao sobrevivente, `google_place_id` move como hoje, mapeamento Tripadvisor idem. Sem a regra de endereço, a fórmula nome/distância/categoria e as faixas 0,85 / 0,65 permanecem.
8. Par já gravado como `KEPT_SEPARATE` com `resolved_by` nulo é reavaliado. `KEEP_SEPARATE` de admin (`resolved_by` preenchido), `PENDING_REVIEW` e `MERGED` não são reabertos.
9. Na subida, `DedupHealOnStartup` chama `resolveOutstanding` uma vez, mesmo com `VOY_JOBS_ENABLED=false`. Default de `voy.places.dedup.heal-on-startup` = true. Testes desligam, salvo o IT desta cura.
10. Listas (`/discover`, `/v1/places`, `/recommendations`, busca) já ocultam `merged_into_id`. Depois da fusão, o discover de Gramado devolve um único item para esse ponto. A posição 28/36 da issue não é critério: o ranking local-first é da #80.

Erro: falha do heal na subida registra log e não impede o boot. Par inválido no admin continua 404/409. Esta issue não muda o 400 vs 422 do dedup (#89).

## Impact

**Muda**

- Score de dedup passa a fundir nomes distintos quando endereço com número, distância ≤ 50 m e categoria/`google_types` compatíveis fecham.
- Fallback, upsert, `saveIfAbsent`, ingestão e curadoria deixam de criar segunda linha nesse caso.
- Pares `KEPT_SEPARATE` automáticos são reavaliados.
- Subida da aplicação cura duplicatas já publicadas, sem job noturno e sem admin.

**Não muda**

- Contrato HTTP de discover, nearby, search, recommendations e `POST /v1/admin/places/dedup/{id}/resolve`.
- Faixas 0,85 / 0,65 e pesos 0,50 / 0,35 / 0,15 quando a regra de endereço não se aplica.
- Ranking, LocalScore, exclusões duras, raio, paginação, TTL do Google.
- `OwnBasePlaceMatcher` por nome idêntico (caixa 50 m, ignora `GOOGLE`) permanece; o matcher de endereço é um passo seguinte.
- Schema: V1–V46 intactas. Esta issue não adiciona migration.
- Nenhuma lista, seed ou `if` por Gramado, Canela, id 3, id 33 ou pelo nome da fonte.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `EntityResolutionService` | **Editar** — score efetivo, reavaliação de `KEPT_SEPARATE` automático |
| `PlaceNameNormalizer` | **Reuso** — nome; endereço não entra aqui |
| `PlaceAddressNormalizer` | **Criar** em `domain` — dobra, abreviação de logradouro, número obrigatório |
| `PublishedPlaceAddressMatcher` | **Criar** em `domain` — candidatos publicados ≤ 50 m, inclusive `GOOGLE` |
| `OwnBasePlaceMatcher` | **Reuso** — casamento por nome da base própria |
| `PlacePersistService` (`findExisting`, `upsertPreservingOrigin`, `saveIfAbsent`) | **Editar** |
| `CurationService` / `OpenDataIngestionService` | **Editar** só o ponto de casamento, via matcher compartilhado |
| `DedupCandidateRepository` / JPA / Relational | **Editar** se o save já atualiza pelo id; senão o update do par reavaliado |
| `HardExclusionPolicy` / queries `merged_into_id IS NULL` | **Reuso** |
| `GoogleFallbackService` | **Reuso** — já chama `upsertPreservingOrigin` |
| `EntityResolutionJob` | **Reuso** |
| `DedupHealOnStartup` | **Criar** (`ApplicationRunner`, ao lado de `AdminBootstrap`) |
| `PlaceDedupResolveService` / controller admin | **Intocado** |
| Flyway | **Nenhuma** migration nova |

Busca de reuso: não há normalizador de endereço; `SponsorKeyNormalizer` está em `infrastructure` e o domain não pode usá-lo. Não criar dicionário PT/EN nem chamada de tradução.

## Surface

`nenhum` contrato novo. Discover, nearby, search e recommendations seguem o JSON atual. Depois da cura, o mesmo `placeId` / nome sobrevivente aparece uma vez. Admin dedup permanece `POST /v1/admin/places/dedup/{id}/resolve` com `MERGE` / `KEEP_SEPARATE`.

Propriedades novas em `voy.places.dedup.*`:

- `address-match-meters=50`
- `heal-on-startup=true`

i18n: nenhuma chave nova.

## Landing

**domain**

- `service/PlaceAddressNormalizer.java` (novo)
- `service/PublishedPlaceAddressMatcher.java` (novo)
- `service/EntityResolutionService.java`
- `service/PlacePersistService.java`
- `service/CurationService.java`
- `service/OpenDataIngestionService.java` (só se o matcher de endereço não for alcançado por `resolveIncoming`)
- `repository/PlaceRepository.java` — default de candidatos publicados na caixa, se o matcher não reusar `findResolvablePlacesWithoutPhotosNear` + filtro
- `repository/DedupCandidateRepository.java` — só se faltar update do par existente

**infrastructure**

- `repository/jpa/PlaceJpaRepository.java` / `relational/RelationalPlaceRepository.java` — só se a query nova for necessária
- `repository/jpa/DedupCandidateJpaRepository.java` / `relational/RelationalDedupCandidateRepository.java` — update pelo id
- `config/DedupHealOnStartup.java` (novo)
- `resources/application.yaml` — `address-match-meters`, `heal-on-startup`
- `src/test/resources/application.yaml` — `heal-on-startup: false`

**application**

- nenhum controller novo

**migration**

- nenhuma. Não editar V1–V46. Não criar V47.

**testes** (Postgres real + Flyway, `IT_DATASOURCE_*`; H2, memória e Mockito sozinhos não fecham)

- `PlaceAddressNormalizerTest` — `Av.` / `Avenida`, número, endereço sem número não casa
- `EntityResolutionServiceTest` — par PT/EN no mesmo endereço e ≤ 50 m cai em `AUTO_MERGE`; nomes distintos sem número ou a > 50 m não sobem de faixa só pelo endereço; faixas 0,85 / 0,65 intactas no caso de nome igual
- `PublishedPlaceAddressMatcherTest` — casa `GOOGLE` publicado; ignora absorvido e `PENDING_REVIEW`; empate pelo menor id
- `PlacePersistServiceTest` — upsert e `saveIfAbsent` não inserem a segunda linha; nome gravado permanece
- `CurationServiceTest` — indicação com nome em outro idioma no mesmo endereço vincula
- `EntityResolutionFlowTest` — job funde o par; `KEPT_SEPARATE` automático é reavaliado; `KEEP_SEPARATE` de admin permanece
- IT Postgres: `DuplicatePlacesDedupPostgresTest` (nome livre) — schema Flyway até V46; insere o par genérico (nomes distintos, mesmo endereço com número, ≤ 50 m); `resolveOutstanding` funde; discover HTTP no ponto da issue não devolve os dois nomes; categorias distintas no mesmo número não fundem; heal-on-startup no IT dedicado
- `DiscoverHttpPostgresTest` ou o IT novo — `GET /v1/places/discover` no Postgres migrado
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

## Criteria

1. Dois lugares publicados com nomes normalizados diferentes, mesmo endereço com número de porta, distância ≤ 50 m e categoria/`google_types` compatíveis recebem score efetivo ≥ 0,85 e `EntityResolutionService.decide` devolve `AUTO_MERGE`.
2. A regra vale para qualquer par de nomes (PT/EN é o exemplo da issue, não um caso especial) e para qualquer destino. Nenhum código de produção cita Gramado, Canela, `"Fonte do Amor Eterno"`, `"Eternal Love Fountain"`, id 3 ou id 33.
3. Endereço sem número de porta, número diferente, distância > 50 m, ou categorias/`google_types` ambos preenchidos e incompatíveis **não** disparam a regra de endereço. A fórmula nome/distância/categoria e as faixas 0,85 / 0,65 continuam nesses pares.
4. `resolveOutstanding` / `EntityResolutionJob` funde o par: menor id sobrevive, o outro recebe `merged_into_id`, vínculos e `google_place_id` seguem a fusão já existente.
5. `GET /v1/places/discover` (e nearby / recommendations / search, que já ocultam absorvido) devolve um único item para o par curado. O teste não exige as posições 28 e 36.
6. Fallback / `upsertPreservingOrigin` / `saveIfAbsent` com nome em outro idioma, mesmo endereço e ≤ 50 m atualizam o sobrevivente e não inserem linha nova. O nome gravado permanece quando o casamento foi por endereço.
7. Curadoria com nome em outro idioma no mesmo endereço vincula ao lugar existente e não cria linha `CURATOR` duplicada.
8. Par `KEPT_SEPARATE` com `resolved_by` nulo é reavaliado e pode fundir. Par com `resolved_by` preenchido (`KEEP_SEPARATE` de admin) permanece separado.
9. Na subida, com `heal-on-startup=true`, `resolveOutstanding` roda mesmo com jobs agendados desligados e funde duplicatas já gravadas. Testes padrão deixam o heal desligado.
10. Categoria em branco nos dois lados ainda permite a regra se o endereço com número e a distância fecharem; se os dois tiverem `google_types`, exige pelo menos um tipo em comum.
11. Testes de unidade da regra e ITs contra Postgres migrado pelo Flyway até V46 cobrem fusão, discover HTTP, upsert e heal. Mockito ou H2 sozinhos não fecham o critério.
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

## Sobreposição com as irmãs #80–#99

| Issue | Relação |
| --- | --- |
| #80 | Discover/nearby saem por distância; esta issue só tira a linha absorvida. Não mudar comparador nem LocalScore. Teste de #95 afirma unicidade, não ordem. |
| #81 | Jobs desligados em produção. Por isso a cura na subida não depende de `VOY_JOBS_ENABLED`. |
| #82 | Nearby V1: `saveIfAbsent` passa a reusar `findExisting`; ranking do nearby fica com a #82. |
| #89 | Contrato HTTP do admin dedup permanece o de `develop`. |
| #91 | `address` continua `varchar(100)` neste plano. |
| #96 | Seed de teste nas recomendações; fora daqui. |
| #97 | Possível duplicata por nome quase igual na busca; a normalização de nome já cobre maiúsculas. Esta issue não trata registro fantasma. |
| #93, #94, #98, #83–#88, #90, #92, #99 | Sem toque neste Landing. |

Antes de implementar, rebase em `develop` se outra irmã já tiver mergeado arquivos do Landing (`PlacePersistService`, `EntityResolutionService`, `application.yaml`, ITs de discover).

## Decisões acordadas

Marlon pediu execução autônoma. Cada ponto aberto lista opções; a recomendação foi adotada.

### D1 — Sinal para nomes em idiomas diferentes

- A: Dicionário PT/EN ou tradução automática.
- B: Mesmo endereço normalizado **com número de porta** + distância ≤ 50 m + categoria/`google_types` compatíveis ⇒ `AUTO_MERGE`, mesmo com similaridade de nome baixa.
- C: Endereço + coordenadas só mandam o par para `PENDING_REVIEW`.

**Adotada: B.** C exige trabalho manual por lugar. A não cobre o próximo idioma nem o próximo destino.

### D2 — Categoria e `google_types`

- A: Exigir categoria normalizada igual.
- B: Compatível se as categorias forem iguais, ou se pelo menos uma estiver em branco; se as duas categorias estiverem em branco e os dois tiverem `google_types`, exigir um tipo em comum; categorias preenchidas e diferentes nunca fundem só pelo endereço.
- C: Ignorar categoria.

**Adotada: B.** Linhas Google da V1 muitas vezes não têm `category`. C fundiria hotel e restaurante no mesmo número.

### D3 — Normalização de endereço

- A: Igualdade exata da string gravada.
- B: Dobrar caixa/acento/pontuação, expandir `av`/`avenida` e `r`/`rua`, exigir o mesmo número e sobreposição dos tokens da rua.
- C: Só geohash, sem endereço.

**Adotada: B.** O Google grava `vicinity` / `formattedAddress` com grafias diferentes. Sem número, a regra de endereço não fecha.

### D4 — Pares `KEPT_SEPARATE` já gravados

- A: Nunca reavaliar par existente (`persistPair` atual).
- B: Reavaliar só `KEPT_SEPARATE` com `resolved_by` nulo.
- C: Reavaliar todo `KEPT_SEPARATE`, inclusive decisão de admin.

**Adotada: B.** `resolved_by` já distingue cura automática de `KEEP_SEPARATE` humano. Sem migration.

### D5 — Curar duplicatas já em produção

- A: Só o `EntityResolutionJob` noturno.
- B: `resolveOutstanding` uma vez na subida (`heal-on-startup`, default true), independente de `VOY_JOBS_ENABLED`.
- C: Admin `MERGE` dos ids 3 e 33.

**Adotada: B.** A depende de jobs que o QA (#81) indica desligados. C viola o princípio de zero trabalho manual por destino. Testes deixam o heal desligado, salvo o IT da cura.

### D6 — Casamento na persistência

- A: Só o job, depois do insert.
- B: Depois do matcher por nome, um matcher de endereço em linhas publicadas (incluindo `GOOGLE`) no `findExisting`; upsert preserva o nome gravado quando os nomes diferem.
- C: Fazer `OwnBasePlaceMatcher` deixar de ignorar `GOOGLE` e casar só por nome.

**Adotada: B.** Sem isso o fallback recria o par a cada página incompleta. C quebraria o contrato da #67 (base própria primeiro, nome idêntico).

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

**Adotada: B.** 30 m pode falhar com pinos Google ligeiramente distintos no mesmo número. 500 m fundiria vizinhos da mesma avenida.

## Próximo passo

Revisão humana deste plano. Implementação numa janela nova: `/speckit.lean-checks` lê `specs/95-duplicate-places/plan.md` e `checks.md`. Esta conversa não implementa.
