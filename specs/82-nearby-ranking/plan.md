# Nearby usa o ranking local-first (Issue #82)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #82 (QA 31/12/2026 contra produção, `develop` @`6fcf079`) + spec `specs/67-v2-nearby-local-first/` + decisões da #67 (`7654957975`, `7912476936`, `7912610676`) + login #72/#73/#75 já em `develop`.
> Branch: `fix/82-nearby-ranking`. Slug: `specs/82-nearby-ranking/plan.md`.
> Feedforward: Work Item `ISSUE-82` não existia; sessão anterior desta issue não existia. Parent: `ISSUE-67` (V2 nearby local-first). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs do mesmo QA (#80–#99) correm em paralelo. Este plano fica só no ranking e nos campos V2 de `GET /v1/places`. A #80 (fórmula local-first, `is_local`, filtro de tipo) e a #81 (base própria vazia / jobs) ficam de fora.

## Problem

Quem sofre: o app que ainda chama `GET /api/registration/v1/places`. A decisão da #67 para a lista de próximos é distância como filtro duro e ordem por relevância local (`LocalRelevanceComparator`: locais por LocalScore, demais, “em observação” no fim). Em produção o nearby sai só por distância nos 5 pontos do QA. “Méqui 1000” aparece em 4º em São Paulo, igual ao discover, e nenhum item vem marcado como local.

Causa no código em `develop` @`6fcf079`:

- `GetNearbyPlacesService.compare` (e o cursor `isAfter`) ordena só por distância, id e `googlePlaceId`.
- `normalizePlace` reconstrói o `Place` sem `origin`, `isLocal`, `inObservation`, `lastResort`, `localScore` nem `localScoreSignals`. `PlaceResponse.fromDomain` então devolve `isLocal=false` mesmo quando a linha no banco é local.
- `voy.places.v2.nearby-enabled` está `false` em `application.yaml`, e **nenhuma classe Java lê essa propriedade**. Ligar a flag no Render não muda o nearby.
- A query `findNearbyPlacesByCoordinates` já devolve `PlaceModel` completo (`SELECT *`); o repositório não é a causa.

Verdade desejada: com o ranking V2 ligado (default deste plano), `GET /v1/places` ordena o conjunto do raio com o mesmo `LocalRelevanceComparator` do discover, pagina de forma estável nessa ordem, e devolve `origin`, `isLocal`, `inObservation` e `lastResort`. O contrato V1 permanece: raio padrão 5 km, token inválido **400** + `DefaultResponse`, página de 20, preenchimento Google quando a página não enche, exclusões duras já aplicadas. A #82 não recalcula LocalScore, não redefine `is_local` e não filtra tipo de visita.

## Flow

1. Cliente chama `GET /api/registration/v1/places?latitude&longitude` (raio default 5000 m) com `Authorization: Bearer <API_ACCESS_TOKEN>` quando `REQUIRE_API_TOKEN=true`.
2. `PlaceController.getNearbyPlaces` continua delegando a `GetNearbyPlacesUseCase`. Não roteia para `DiscoverPlacesUseCase`.
3. `GetNearbyPlacesService` lê `voy.places.v2.nearby-enabled` (default **true** neste plano). Token inválido, expirado ou de outra busca continua `InvalidPaginationTokenException` → **400**.
4. Carrega o snapshot do banco no raio (`findNearbyPlacesByCoordinates`), aplica `placeType` e `HardExclusionPolicy` como hoje.
5. Flag ligada: ordena snapshot e pendentes Google com `LocalRelevanceComparator`, distância em km e hotspot via `LocalScoreSignalsPort.hotspotOf(localScoreSignals)`. Flag desligada: mantém a ordem atual por distância, id e `googlePlaceId`.
6. A página de 20 é montada nessa ordem. Página incompleta ainda chama o Google Nearby da V1, persiste e reordena o conjunto com o mesmo comparador.
7. Cada item da resposta passa por um `normalizePlace` que preserva os campos V2. `PlaceController` mapeia com `PlaceResponse.fromDomain`.
8. Há próxima página quando ainda há snapshot depois do cursor, pendente Google ou token Google. O token HMAC continua amarrado a lat/lng/raio/`placeType` e ao TTL. Com ranking ligado, o cursor identifica o último lugar da ordem local (versão nova do token). Token da versão antiga, com ranking ligado, responde **400**.
9. Zero resultados na primeira página continua o fluxo atual do controller (lista vazia / 204 conforme o contrato V1 já coberto pelos testes). Parâmetro obrigatório ausente continua **400**.

## Impact

**Muda**

- `GET /v1/places` passa a ordenar por relevância local quando `voy.places.v2.nearby-enabled=true`.
- Default da flag em `src/main/resources/application.yaml` passa a `true`, lido de fato pelo serviço. Env opcional `VOY_PLACES_V2_NEARBY_ENABLED`.
- Itens do nearby passam a expor `origin`, `isLocal`, `inObservation`, `lastResort` quando o domínio os tem.
- Token de paginação do nearby ganha cursor compatível com a ordem local; versão antiga com ranking ligado → **400**.
- Testes novos contra Postgres migrado pelo Flyway provam ordem local ≠ ordem só por distância, campos V2 na resposta, página 2 sem pular/repetir, e contrato V1 (5 km, 400).

**Não muda**

- Path, query params, raio padrão 5 km, tamanho de página 20, **400** de token V1, preenchimento Google da V1, retries do `next_page_token` Google.
- `GET /v1/places/discover` (raio 10 km, snapshot, fallback V2, **422** de token).
- `POST /v1/places/search`, `GET /v1/places/recommendations`, detalhes, login, rate limit, senha.
- Fórmula do LocalScore, regra de `is_local`, `is_chain`, zonas `tourist_hotspot`, filtro de tipo/`locality` (#80).
- URIs OSM/FSQ/Cadastur, `VOY_JOBS_ENABLED`, hibernação do Render (#81).
- Schema: nenhuma migration. V1–V46 intactas. Sem V47.
- App mobile. Sem lista manual de hotspot, sem curador preenchendo `is_chain`, sem coluna/tabela de admin, sem seed de curador.

**Sobreposição com irmãs**

- **#80** mexe em `LocalPlaceSignals`, `LocalScoreCalculator`, `LocalRelevanceComparator`, `HardExclusionPolicy` / `GoogleFallbackTypes` e no discover. Este plano **reusa** o comparador e a política atuais e **não edita** essas classes. Depois da #80, o nearby herda a fórmula nova sem segundo ranking.
- **#81** é ingestão e jobs. Sem isso a base continua Google; o comparador ainda assim ordena o que existir (`is_local` / `local_score` / `em_observacao` já gravados). Os testes da #82 inserem essas colunas no Postgres.
- **#94** é paginação da busca. Não editar `SearchPlaces*`.
- **#95** é dedup no discover. Não editar entity resolution.
- Arquivos compartilhados a evitar: `DiscoverPlacesService`, `LocalScoreCalculator`, `LocalRelevanceComparator`, `HardExclusionPolicy`, `PlaceJpaRepository` (`ORDER BY` SQL de distância é reordenado em Java), `application` de search/recommendations, `render.yaml` (a flag não precisa de env no blueprint se o default de produção for `true`).

**Dependência de efeito em produção**

Com scores empatados ou nulos, `LocalRelevanceComparator` desempata por distância. Enquanto a #80/#81 não mudarem score/`is_local`, o QA de produção ainda pode ver ordem parecida com distância. A #82 fecha o buraco de **usar** o ranking e de **devolver** os campos. O critério de aceite desta issue prova a ordem com linhas que já têm `is_local` e `local_score` distintos.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `GetNearbyPlacesService` | **Editar** — ler a flag, ordenar com o comparador, cursor da ordem local, preservar campos V2 em `normalizePlace` |
| `LocalRelevanceComparator` | **Reuso** — não editar (#80) |
| `LocalScoreSignalsPort` | **Reuso** — hotspot do grupo “em observação” |
| `HardExclusionPolicy` | **Reuso** — já chamado no nearby |
| `NearbyPaginationToken` | **Editar** — cursor/versão para a ordem local; `bindingOf` usado pelo discover permanece |
| `PlaceController` | **Intocado** no roteamento; continua `GetNearbyPlacesUseCase` |
| `DiscoverPlacesService` / `DiscoverPlacesUseCase` | **Intocado** |
| `PlaceResponse` | **Reuso** — já copia campos V2 se o domínio os tiver |
| `PlaceJpaRepository.findNearbyPlacesByCoordinates` | **Intocado** |
| `Place` / `PlaceModel` | **Reuso** — colunas V26/V30 já existem |
| Flyway | **Nenhuma** migration nova |

## Surface

Contexto: `/api/registration`.

**`GET /v1/places`**

| Item | Valor |
| --- | --- |
| Query | `latitude`, `longitude` obrigatórios; `radius` default **5000**; `placeType`; `nextPageToken` |
| 200 | `NearbyPlacesResponse` com até 20 itens. Campos aditivos já existentes em `PlaceResponse`: `origin`, `isLocal`, `lastResort`, `inObservation` |
| 400 | Token inválido/expirado/versão antiga com ranking ligado (`DefaultResponse`, contrato V1). Params obrigatórios ausentes |
| 204 | Sem resultados na primeira página, se o contrato V1 atual já devolver 204 |
| Auth | `Authorization: Bearer` = `API_ACCESS_TOKEN` quando `REQUIRE_API_TOKEN=true`. Sem mudança |

Ordenação com ranking ligado: `is_local` por LocalScore desc e distância; depois os demais por LocalScore (nulo por último) e distância; por fim `em_observacao` por hotspot desc e distância. Distância continua filtro duro do raio.

**`GET /v1/places/discover`**: contrato intacto.

i18n: nenhuma chave nova. Token inválido reusa `error.places.pagination.token.invalid`.

Config:

- `voy.places.v2.nearby-enabled` default **true** em `src/main/resources/application.yaml`
- override `${VOY_PLACES_V2_NEARBY_ENABLED:true}`
- `src/test/resources/application.yaml` pode permanecer `false` para os testes V1 de ordem por distância; os ITs de ranking ligam a flag

OpenAPI: a descrição de `GET /v1/places` passa a dizer que a ordem é relevância local quando a flag está ligada, com raio 5 km e token V1. Sem endpoint novo.

## Landing

Só o que a implementação vai criar ou editar. Sem `src/` neste passo de plano.

**domain**

- `service/GetNearbyPlacesService.java` — flag, `LocalRelevanceComparator`, `LocalScoreSignalsPort`, cursor, `normalizePlace` com campos V2. Arquivo hoje com 492 linhas; permanecer abaixo de 1000.
- `utils/NearbyPaginationToken.java` — versão/cursor da ordem local. `bindingOf` intacto para o discover.

**application**

- nenhum controller novo. `PlaceController` só se o OpenAPI da operação nearby precisar da frase de ordenação.

**infrastructure**

- `src/main/resources/application.yaml` — default `nearby-enabled: true` e env `VOY_PLACES_V2_NEARBY_ENABLED`
- OpenAPI da operação nearby, se a descrição viver no controller ou em `OpenApiConfig`

**docs** (na implementação, não neste plano)

- `docs/changes/2026-12-31-nearby-local-ranking.md`

**testes** (ITs contra Postgres real + Flyway, `IT_DATASOURCE_*`; H2 e Mockito sozinhos não fecham a issue)

- `GetNearbyPlacesLocalRankingTest` — unidade: com flag ligada, local com score alto vem antes de não local mais perto; com flag desligada, ordem por distância. Não inflar `GetNearbyPlacesServiceTest` (789 linhas).
- `NearbyPaginationTokenTest` — token novo round-trip; versão antiga rejeitada quando o decoder da ordem local estiver ativo
- `NearbyLocalRankingHttpPostgresTest` — IT HTTP + Postgres Flyway: dois lugares no raio, o mais longe `is_local=true` com score alto sai primeiro; resposta traz `isLocal=true` e `origin`; página 2 continua a ordem sem repetir id; raio default 5 km exclui lugar a >5 km; token lixo → **400**
- `NearbyV2V1FlagHttpPostgresTest` — ampliar: com flag ligada o contrato V1 (400, 5 km, paginação) permanece **e** a ordem deixa de ser só distância quando os scores diferem
- `NearbyV2V1HttpPostgresTest` / `V1NearbyContractTest` — continuam verdes com a flag de teste desligada ou com asserts de contrato, não de ordem local
- `ArchitectureFitnessTest`, `ApiDocumentationValidatorTest`
- `./mvnw clean verify` verde

**fora do Landing**

- `LocalScoreCalculator`, `LocalPlaceSignals`, `LocalRelevanceComparator`, `HardExclusionPolicy`, `DiscoverPlacesService`, jobs, adapters OSM/FSQ/Cadastur
- `PlaceJpaRepository` / migrations V1–V46
- search, recommendations, login
- `render.yaml` (default `true` dispensa env no blueprint)
- comentário ou javadoc que explique comportamento
- arquivo com mais de 1000 linhas

## Criteria

1. Com `voy.places.v2.nearby-enabled=true`, `GET /v1/places` ordena pelo `LocalRelevanceComparator` (locais por LocalScore → demais → em observação por hotspot/distância), não só por distância. Distância permanece filtro do raio.
2. Um lugar `is_local=true` mais longe, com LocalScore maior, sai antes de um não local mais perto, quando ambos estão no raio.
3. A resposta do nearby inclui `isLocal`, `origin`, `inObservation` e `lastResort` coerentes com a linha de domínio; `normalizePlace` não zera esses campos.
4. Contrato V1 permanece: raio padrão 5 km, página 20, token inválido **400** + `DefaultResponse`, `GET /v1/places` não passa a usar o raio 10 km nem o token **422** do discover.
5. Paginação com ranking ligado: a página 2 continua a ordem local, sem repetir nem pular id da página 1. Token da versão só-distância, com ranking ligado, responde **400**.
6. Flag desligada restaura a ordem por distância, id e `googlePlaceId` e o token V1 atual.
7. Default de produção da flag é `true` e o serviço lê a propriedade. Env `VOY_PLACES_V2_NEARBY_ENABLED` sobrescreve.
8. Página incompleta ainda completa com o Google da V1; os hits entram na mesma ordem local e nas exclusões duras já existentes.
9. Esta issue não altera LocalScore, `is_local`, `is_chain`, filtro de tipo, discover, ingestão nem jobs (#80, #81).
10. Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
11. ITs da ordem e dos campos V2 rodam contra Postgres migrado pelo Flyway. Mockito ou H2 sozinhos não fecham o critério.
12. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
13. `./mvnw clean verify` verde com `IT_DATASOURCE_*`. `ArchitectureFitnessTest` e `ApiDocumentationValidatorTest` verdes.

## Fora de escopo

- Recalcular ou corrigir LocalScore, marcar `is_local` só com prova OSM/FSQ/Cadastur/curador/first-party, rebaixar rede/zona além do comparador atual, filtrar hotel/cidade/`locality` (#80).
- Configurar dados abertos, jobs noturnos, plano Render sem hibernação (#81).
- Trocar o app para `/discover`.
- Mudar raio V1 para 10 km ou unificar paginação com o discover.
- First-party, lista manual de hotspot, seed de curador, PR, merge, comentário em issue.

## Decisões acordadas

Marlon pediu execução autônoma. Cada ponto aberto lista opções; a recomendação foi adotada.

### D1 — Como o nearby passa a ranquear

- A: Rotear `GET /v1/places` para `DiscoverPlacesService` quando a flag estiver ligada.
- B: Manter fonte V1, raio 5 km, fill Google e token 400; só trocar a ordem para `LocalRelevanceComparator`.
- C: Pedir ao app para chamar `/discover` e deixar o nearby como está.

**Adotada: B.** A spec #67 e `NearbyV2V1FlagHttpPostgresTest` exigem contrato V1 mesmo com a flag ligada. A #82 pede ranking, não troca de consumidor. A opção A mudaria raio, fallback e status de token. A opção C deixa o endpoint de produção errado.

### D2 — Default da flag

- A: Ligar a flag no código com default `false`; produção só muda com env no Render.
- B: Default `true` no `application.yaml` de produção, env como kill switch.
- C: Remover a flag e sempre ranquear.

**Adotada: B.** O QA mostrou produção ordenando por distância. Default `false` manteria o bug até trabalho manual no dashboard. A flag nunca foi lida pelo Java; o default `true` faz o deploy corrigir a ordem. O yaml de teste pode continuar `false` para a suíte V1 de distância.

### D3 — Campos V2 na resposta do nearby

- A: Só mudar a ordem; deixar `normalizePlace` como está.
- B: Preservar `origin`, `isLocal`, `inObservation`, `lastResort`, `localScore` e `localScoreSignals` no `Place` devolvido.

**Adotada: B.** O QA registrou que nenhum item do nearby vinha marcado como local. Sem B, `PlaceResponse` continua serializando `isLocal=false` mesmo com a linha local no banco. A regra de **quando** `is_local` é verdadeiro continua na #80.

### D4 — Paginação depois da nova ordem

- A: Manter cursor `(distanceCm, placeId, googlePlaceId)`.
- B: Cursor/versão novos alinhados à ordem local; token antigo com ranking ligado → 400.
- C: Reusar a tabela `discover_snapshot` do discover.

**Adotada: B.** O cursor por distância pula e repete itens quando a ordem não é distância. A tabela de snapshot do discover é superfície da #80/#67 e acoplaria o nearby ao fluxo V2 de 10 km. Tokens V1 expiram em 30 min; 400 na versão antiga é o contrato já usado para token inválido.

### D5 — Fronteira com a #80 e a #81

- A: Nesta issue, também corrigir fórmula, `is_local`, filtro de tipo e ingestão.
- B: Só plugar o comparador e os campos V2; testes inserem `is_local`/`local_score`; #80 e #81 seguem nas branches delas.

**Adotada: B.** Dezenove issues irmãs editam o mesmo QA. Mexer em `LocalScoreCalculator` / `HardExclusionPolicy` / jobs geraria conflito e misturaria aceite. O efeito pleno em produção (Méqui rebaixado, `isLocal` verdadeiro sem fixture) depende da #80/#81; o aceite da #82 é o nearby **usar** o ranking e **expor** os campos.

### D6 — Schema

- A: V47 com índice ou coluna de ranking.
- B: Sem migration; colunas `is_local`, `local_score`, `em_observacao`, `local_score_signals` já existem.

**Adotada: B.** A query nearby já lê a linha inteira. Índice novo não é necessário para ordenar dezenas/centenas de linhas no raio de 5 km. V47 fica livre para outra irmã; se alguma tomar V47 antes do merge, esta issue continua sem migration.

### D7 — `ORDER BY` SQL por distância

- A: Trocar o `ORDER BY` de `findNearbyPlacesByCoordinates` para LocalScore.
- B: Deixar o SQL; o serviço reordena em Java.

**Adotada: B.** Discover também usa essa query. Editar o repositório compartilhado aumenta conflito com a #80. A ordem HTTP é a do serviço.

## Próximo passo

Revisão humana deste plano. Implementação em janela nova: `/speckit.lean-checks` não roda nesta conversa de planejamento. Os checks executáveis estão em `specs/82-nearby-ranking/checks.md` para `/speckit.verify`. Sem código de produção neste commit.
