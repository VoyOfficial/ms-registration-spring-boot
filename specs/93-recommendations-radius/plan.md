# Raio das recomendações respeita o `range` pedido (Issue #93)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #93 (QA 31/12/2026 contra produção no Render, `develop` @ `6fcf079`) + spec `specs/67-v2-nearby-local-first/` (Criteria 13: `/recommendations` só patrocinados com seed desligada) + contrato atual de `GET /v1/places/recommendations`.
> Branch: `fix/93-recommendations-radius`. Slug: `specs/93-recommendations-radius/plan.md`.
> Feedforward: Work Item `ISSUE-93` não existe em `docs/obsidian/Work Items/`. Sessão da issue: não achou. Parent: nenhum. Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs em paralelo (#80–#99). #85, #86, #87 e #90 também tocam `GetRecommendedPlacesService`. #90 (404 lento) compartilha a expansão de raio. Este plano **não** implementa essas issues. A mudança fica mínima.

## Problem

Quem sofre: o usuário do app em Porto Alegre (e qualquer coordenada cujo `range` pedido não alcança Gramado/Canela). Hoje `GET /api/registration/v1/places/recommendations?latitude=-30.0410&longitude=-51.2229&range=50` responde **200** com os **11** patrocinados de Gramado/Canela, a **79–84 km** (ex.: "Lago Negro" a 79,3 km, "Fonte do Amor Eterno" a 81,0 km).

Causa no código em `GetRecommendedPlacesService.findActiveRecommendedPlaces` (loop nas linhas 136–163):

1. O `range` pedido (aqui 50 km) é só o raio **inicial**. Enquanto a lista tiver menos lugares do que `minimumPlaces`, o raio cresce de `INCREMENTAL_BOUNDING_BOX_RADIUS_KM` (5 km) até `LIMIT_MAX_BOUNDING_BOX`.
2. Em produção o Render define `LIMIT_MAX_BOUNDING_BOX=100` (`render.yaml`). Com `range=50`, a expansão segue 55, 60, … até achar patrocinados. O bounding box de 80 km já inclui os 11 seeds; o haversine em `scorePlace` filtra pelo raio **já expandido**, então 79–84 km passam.
3. O bounding box é um quadrado: os cantos passam do raio. O haversine já existe, mas usa o raio expandido, então não segura o `range` pedido.
4. Sem `range`, o default é 10 km e a mesma expansão sobe até o teto. Em Porto Alegre isso também devolve Gramado.

O yaml local defaulta o teto em 50 km; o vazamento da QA só aparece com o teto 100 de produção. Os testes unitários atuais **afirmam** a expansão (`shouldExpandBoundingBoxWhenInitialRadiusHasInsufficientPlaces`, `shouldExpandRadiusWhenFirstBoundingBoxIsEmpty`).

Verdade desejada: o `range` (ou o default de 10 km) é teto duro. Só entram recomendações ativas cuja distância haversine até o usuário é `<=` esse raio. Porto Alegre com `range=50` **não** devolve Gramado. Sem candidato no raio, o contrato vazio atual permanece (**404** `error.places.recommendation.not.found` na primeira página).

## Flow

1. Cliente → `GET /api/registration/v1/places/recommendations?latitude&longitude&range&pageSize&nextPageToken` (contexto `/api/registration`) → `PlaceController.getRecommendedPlaces` → `GetRecommendedPlacesUseCase`.
2. `range` omitido → raio efetivo = `voy.services.places.initialDefaultBoundingBoxRadiusKM` (10 km). `range` presente e `>= 0` → esse valor. `range` `>` `limitMaxBoundingBox` → `PlaceSearchRangeExceededException` → **400**. (`range` negativo continua caindo no default: isso é a #87, fora deste plano.)
3. Uma única consulta: `GeoCalculator.boundingBox` no raio efetivo → `PlaceRepository.findPlacesWithinBoundingBox`. Sem loop de expansão.
4. Filtros já existentes, nesta ordem: `HardExclusionPolicy`, recomendação ativa (`status`, janela `start`/`end`), haversine `GeoCalculator.haversineKm` `<=` **raio efetivo** (não um raio expandido). Canto do quadrado além do raio sai aqui.
5. Ordenação inalterada: ranking (nulos por último), depois distância. Paginação por offset inalterada. Seed V2.1, se ligada, continua recebendo o mesmo raio efetivo em metros (`RecommendationSeedPolicy.select`); o seed já filtra haversine no SQL (`findByLocalScoreGreaterThanNear`).
6. Itens → **200** `NearbyPlacesResponse`. Zero itens na primeira página e seed desligada → **404**. Página além do fim com token → **200** lista vazia. `range` acima do teto → **400**. Token inválido continua virando primeira página (#86, fora deste plano). Latitude fora de [-90, 90] continua **404** (#85, fora deste plano).

## Impact

**Muda**

- `range` (e o default 10 km) vira filtro duro de distância. A expansão automática some.
- Porto Alegre com `range=50` deixa de devolver os 11 seeds de Gramado/Canela.
- Sem `range`, Porto Alegre também deixa de alcançar Gramado (default 10 km).
- Consulta de recomendações faz **uma** leitura por bounding box, não uma por passo de 5 km. Isso encurta o 404 vazio; a #90 continua dona de confirmar se 404 em São Paulo é o contrato certo e de qualquer meta de latência.

**Não muda**

- Shape de `NearbyPlacesResponse` / `PlaceResponse`, `recommendationType`, ranking, `pageSize`, tokens `nextPageToken`/`nextTokenPage`.
- 404 quando não há recomendação no raio; 400 quando `range` passa do teto; 400 de `pageSize` acima do máximo.
- Seed V2.1 (`voy.places.recommendations.seed.*`, default desligada) e o corte estrito `local_score > 0,8`.
- Nearby V1, discover, search, cadastro de patrocínio, exclusões duras da #67.
- Validação de latitude/longitude (#85), token inválido (#86), `pageSize<=0` e `range` negativo (#87).
- Valor de `LIMIT_MAX_BOUNDING_BOX` no Render (100) e no yaml (50). O teto continua só rejeitando `range` grande demais.
- Schema: nenhuma migration. V1–V46 intactas. Sem V47.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `GetRecommendedPlacesService` / `GetRecommendedPlacesUseCase` | **Editar** — uma busca no raio efetivo; haversine no mesmo raio; remover o loop |
| `GeoCalculator.boundingBox` / `haversineKm` / `formatDistanceKm` | **Reuso** |
| `PlaceRepository.findPlacesWithinBoundingBox` / `PlaceJpaRepository.findByBoundingBox` | **Reuso** — pré-filtro quadrado; o haversine no service corta canto e excesso |
| `findNearbyPlacesByCoordinates` (SQL haversine do nearby) | **Não reusar nesta entrega** — devolve qualquer lugar no raio, não só patrocinado ativo; exigiria query nova |
| `HardExclusionPolicy` | **Reuso** |
| `RecommendationSeedPolicy` | **Reuso** — já recebe o raio do pedido; não expandir o seed |
| `RecommendedPlacesNotFoundException` / `PlaceSearchRangeExceededException` | **Reuso** |
| `PlaceController` | **Editar só OpenAPI** do parâmetro `range` (teto duro, sem expansão) |
| Flyway / `registration.place` | **Sem mudança de schema**; leitura dos seeds V21/V22 |
| Tipo novo (UseCase, Service, Validator, porta) | **Não criar** |

Busca de reuso: o haversine já está em `scorePlace`. O bug é o raio do filtro acompanhar a expansão. Não há segundo serviço de recomendações.

## Surface

Contexto: `/api/registration`.

**`GET /v1/places/recommendations`**

| Query | Contrato depois deste plano |
| --- | --- |
| `latitude`, `longitude` | Obrigatórios. Formato inválido → **400**. Faixa geográfica continua como hoje (#85). |
| `range` | Opcional, km. Omitido → 10 km. Teto duro de distância. Acima de `limitMaxBoundingBox` → **400** `error.places.recommendation.out.of.range`. |
| `pageSize` | Default 5, máximo 50. `pageSize>50` → **400**. Zero/negativo continua como hoje (#87). |
| `nextPageToken` | Offset atual. Inválido continua primeira página (#86). |

| Status | Quando |
| --- | --- |
| 200 | Há recomendação ativa com haversine `<=` raio efetivo. Cada `distanceFromUserLocation` corresponde a essa distância. |
| 200 lista vazia | Token aponta além da última página. |
| 404 | Primeira página sem recomendação no raio e seed desligada. Chave `error.places.recommendation.not.found`. |
| 400 | `range` acima do teto, `pageSize` acima do máximo, lat/lon ausente ou não numérico. |

OpenAPI: a descrição de `range` passa a dizer que o valor é o raio máximo em km e que a lista não inclui lugar além dessa distância. Sem chave i18n nova.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo de plano.

**domain**

- `src/main/java/br/voy/domain/service/GetRecommendedPlacesService.java` — `findActiveRecommendedPlaces` consulta uma vez no raio efetivo; `scorePlace` filtra haversine nesse raio; remove o `do/while` de expansão. Remove o campo `INCREMENTAL_BOUNDING_BOX_RADIUS_KM` se ficar sem uso. `LIMIT_MAX_BOUNDING_BOX` permanece só na rejeição de `range` excessivo. Arquivo hoje com 262 linhas.

**application**

- `src/main/java/br/voy/application/controller/PlaceController.java` — texto OpenAPI de `range`. Sem mudança de assinatura HTTP.

**infrastructure**

- Nenhuma query nova. Nenhuma migration. Yaml, `render.yaml` e `docker-compose.yml` podem manter `INCREMENTAL_BOUNDING_BOX_RADIUS_KM` (deixa de ser lido pelo service). Não alterar `LIMIT_MAX_BOUNDING_BOX`.

**docs** (na implementação, não neste commit de plano)

- `docs/changes/2026-12-31-recommendations-radius.md` — raio duro, causa da expansão, o que não muda.
- `docs/obsidian/Modules/place.md` — a frase "empty bbox expands radius" deixa de valer.

**testes** (Postgres real + Flyway; H2, repositório em memória e Mockito sozinhos **não** fecham o critério da QA)

- **Criar** `src/test/java/br/voy/domain/service/GetRecommendedPlacesRadiusTest.java` — unidade com `PlaceRepository` mockado: `range=50` em Porto Alegre não devolve seed de Gramado mesmo que o mock entregue o lugar (haversine corta); uma única chamada a `findPlacesWithinBoundingBox`; default 10 km; `range` acima do teto continua 400. Não substitui o IT.
- **Criar** `src/test/java/br/voy/application/controller/RecommendedPlacesRadiusHttpPostgresTest.java` — `@SpringBootTest` + MockMvc no Postgres migrado (`NearbyV2PostgresSupport` ou `PostgresItSupport`), Flyway até V46, seeds V21/V22 presentes. Casos: QA (`lat=-30.0410`, `lon=-51.2229`, `range=50`) → **404**, nenhum dos 11 nomes de Gramado/Canela; Gramado (`RecommendedPlacesTestData`) sem `range` → **200** com patrocinados locais; Gramado com `range=10` → todo `distanceFromUserLocation` `<= 10 km`; propriedade `voy.services.places.limitMaxBoundingBox=100` (igual ao Render) para o caso Porto Alegre/`range=50` falhar se a expansão voltar.
- **Editar** `GetRecommendedPlacesServiceTest` (já tem 1206 linhas: **não acrescentar** teste novo) — os dois casos que exigem expansão passam a afirmar uma única busca e ausência de expansão. Ajustes pontuais de expectativa, sem crescer o arquivo.
- **Editar** setups que injetam `INCREMENTAL_BOUNDING_BOX_RADIUS_KM` se o campo sair do service: `GetRecommendedPlacesServiceTest`, `GetRecommendedPlacesDefaultWindowTest`, `HardExclusionListsTest`, `SponsoredOnlyRecommendationTest`.
- `RecommendedPlacesIntegrationTest`, `NearbyV2SeedHttpPostgresTest`, `SponsoredOnlyRecommendationTest`, `GetRecommendedPlacesDefaultWindowTest`, `HardExclusionListsTest` continuam verdes. Seed com `range=10` segue excluindo "Far Seed".
- `ArchitectureFitnessTest` e `ApiDocumentationValidatorTest` verdes.
- `./mvnw clean verify` verde.

**fora do Landing**

- Qualquer correção das #85, #86, #87, #90 além do efeito colateral de parar a expansão.
- Trocar o 404 vazio por 200 com lista vazia.
- Query SQL haversine nova, PostGIS, índice geo.
- Mudar default 10 km, teto 50/100, page size, ranking, seed.
- Editar V1–V46. Comentário ou javadoc de comportamento. Arquivo novo acima de 1000 linhas. Crescer `GetRecommendedPlacesServiceTest`.

## Criteria

1. `GET /v1/places/recommendations?latitude=-30.0410&longitude=-51.2229&range=50` no schema Flyway com os seeds V21/V22 **não** devolve nenhum dos 11 patrocinados de Gramado/Canela. Com seed desligada a primeira página é **404**.
2. Toda recomendação devolvida tem distância haversine `<=` raio efetivo. `range=50` nunca inclui lugar a 79 km. Canto do bounding box além do raio sai pelo haversine.
3. Sem `range`, o raio efetivo é 10 km e também é teto duro. Porto Alegre sem `range` não recebe Gramado.
4. Em Gramado/Canela, o default 10 km continua **200** com patrocinados ativos locais (seeds dentro de ~10 km do ponto de teste). Ranking e paginação permanecem.
5. `findActiveRecommendedPlaces` faz uma única `findPlacesWithinBoundingBox` por request de busca (sem loop +5 km até o teto).
6. `range` acima de `limitMaxBoundingBox` continua **400**. O teto de produção (100) e o default yaml (50) não mudam de valor.
7. Lista vazia na primeira página continua **404** `error.places.recommendation.not.found`. Página além do fim continua **200** vazia.
8. Seed V2.1, quando ligada, usa o mesmo raio efetivo; lugar com score alto fora do raio continua de fora. Com seed desligada, orgânico não entra.
9. Exclusões duras, janela de recomendação e `status` continuam valendo. Contrato #67 Criteria 13 intacto.
10. OpenAPI de `range` descreve teto duro. `ApiDocumentationValidatorTest` verde.
11. ITs da issue contra Postgres real + Flyway (V46), sem H2 e sem Mockito como única prova. `./mvnw clean verify` verde.
12. Nenhuma migration V1–V46 editada. Sem V47. Sem comentário/javadoc de comportamento. Nenhum arquivo novo ou editado de produção passa de 1000 linhas. `GetRecommendedPlacesServiceTest` não ganha teste novo.
13. #85, #86 e #87 ficam de fora: latitude 123 continua o status atual; token inválido continua primeira página; `pageSize=0` e `range=-1` continuam o comportamento atual.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções, a recomendação adotada e o registro. Criteria 1–13 assumem estes valores.

### A. Expansão além do `range` pedido

1. Manter a expansão até `LIMIT_MAX_BOUNDING_BOX` (comportamento atual; causa da QA).
2. Expandir só quando `range` vem omitido, ainda até o teto.
3. **Não expandir.** O raio efetivo (`range` ou default 10 km) é teto duro.

**Adotada: 3.** A issue pede só recomendações dentro do `range` pedido. Expandir com `range` omitido ainda vazaria Gramado a partir de Porto Alegre. A opção 2 preservaria o vazamento no default.

### B. Filtro de distância real

1. Só haversine no service, reusando `scorePlace`, com o raio efetivo (bounding box continua pré-filtro).
2. Trocar a leitura por SQL haversine no estilo de `findNearbyPlacesByCoordinates`.
3. Os dois: SQL haversine e haversine no service.

**Adotada: 1.** O corte já existe; o defeito é aplicar o raio expandido. Query nova misturaria patrocinado com catálogo geral e aumentaria o overlap com outras issues. Haversine no service já elimina o canto do quadrado.

### C. Resposta quando o raio não tem recomendação

1. Manter **404** na primeira página (contrato atual e OpenAPI).
2. Passar a **200** com `places: []`.
3. **204** como nearby/discover.

**Adotada: 1.** A #93 não pede mudança de status vazio. 200/204 seria contrato novo e colidiria com a #90, que ainda precisa confirmar o 404 de São Paulo.

### D. Default quando `range` é omitido

1. Continuar 10 km (`initialDefaultBoundingBoxRadiusKM`) e tratar como teto duro.
2. Default = `limitMaxBoundingBox` (50 ou 100).
3. Exigir `range` sempre.

**Adotada: 1.** Não muda o default publicado. Com a decisão A, 10 km deixa de ser só o ponto de partida da expansão.

### E. Seed V2.1 e o raio

1. Seed usa o mesmo raio efetivo do pedido (já é o caso em `finish`).
2. Seed ignora `range` e busca no destino inteiro.
3. Seed só entra se a expansão antiga tivesse ocorrido.

**Adotada: 1.** A #67 já manda o seed respeitar o raio (`NearbyV2SeedHttpPostgresTest.seedExcludesFarHighScorePlace`). Nada a alargar.

### F. Teto `LIMIT_MAX_BOUNDING_BOX`

1. Manter yaml 50 e Render 100; o teto só rejeita `range` maior.
2. Unificar produção e yaml em 50.
3. Subir o yaml para 100.

**Adotada: 1.** Unificar teto é mudança de contrato de `range` máximo, fora da #93. Com a expansão desligada, o valor 100 deixa de puxar Gramado para Porto Alegre.

### G. Propriedade de incremento

1. Remover só o campo Java se ficar morto; deixar yaml/env.
2. Remover yaml, `render.yaml`, docker-compose e o campo.
3. Manter o campo e o loop, só capar no `range`.

**Adotada: 1.** Diff mínimo. Env morto não altera comportamento. A opção 3 ainda faria várias queries e manteria testes de expansão.

### H. Overlap com #85, #86, #87, #90

1. Neste branch, só o raio duro da #93. Anotar overlap. Não corrigir validação, token nem o significado do 404 em São Paulo.
2. Aproveitar e corrigir #85/#86/#87 no mesmo service.
3. Tratar #90 junto, inclusive 200 vazio e meta de latência.

**Adotada: 1.** Pedido explícito de mudança mínima. Parar a expansão deve tornar o 404 vazio mais rápido (uma query em vez de ~19 até 100 km), o que ajuda a #90 sem fechar aquela issue.

## Overlap com irmãs

| Issue | Toque em `GetRecommendedPlacesService` | Neste plano |
| --- | --- | --- |
| #85 | Sem validação de faixa lat/lon → 404 | Não validar faixa |
| #86 | `decodeOffset` engole token inválido | Não alterar decode |
| #87 | `pageSize<=0` e `range<0` caem no default | Manter `range >= 0` como hoje |
| #90 | 404 lento em São Paulo; expansão até o teto | Efeito colateral: uma query. Não mudar 404 nem SLA |
| #67 C13 | `/recommendations` só patrocinados | Preservar |
| #98 | Lista sem foto | Fora |

Quem implementar #85/#86/#87/#90 depois precisa rebasear neste arquivo. Não misturar asserts dessas issues nos testes da #93, salvo o critério 13 (não regressão do status atual).

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Abrir pull request, merge, comentário em issue.
- App mobile, fotos (#98), seed de produção, ligar jobs V2.
- Nearby, discover, search.
- Qualquer V47.

## Próximo passo

`/speckit.lean-checks` numa sessão que não gerou este plano, ou implementação a partir de `checks.md` já derivado aqui a pedido do coordenador. Verificador: `/speckit.verify` numa sessão que não implementou o código.
