# Regra local-first no ranking de descoberta (Issue #80)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #80 (QA 31/12/2026, produção Render, `develop` @`6fcf079`) + spec `specs/67-v2-nearby-local-first/` + decisões da #67 (`7654957975`, `7912476936`, `7912610676`) + login/limites/senha já em `develop` (#72, #73, #75).
> Branch: `fix/80-local-first-ranking`. Slug: `specs/80-local-first-ranking/plan.md`.
> Feedforward: Work Item `ISSUE-80`. Sessão de plano `2026-12-31-issue-80-local-first-ranking-lean-plan`. Parent: `ISSUE-67` (V2 nearby local-first, spec e checks em `specs/67-v2-nearby-local-first/`). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs do mesmo QA (#80–#99) correm em paralelo. Este plano fica no ranking local-first. Sobreposição anotada na seção própria. Sem PR, sem merge, sem comentário no GitHub.

## Problem

Quem sofre: quem abre `GET /v1/places/discover` (e, no mesmo QA, `GET /v1/places`) em Gramado, Canela, São Paulo e Porto Alegre. A #67 fechou que a lista de próximos usa distância como filtro duro e relevância local como ordem: locais por LocalScore, demais, “em observação” no fim; redes entram em `hidden`/`value`; exclusões duras em todas as listas. Em produção @`6fcf079` isso não acontece.

O QA viu, nos 5 pontos:

- Discover e nearby saem só por distância.
- `isLocal` e `inObservation` vêm `false` em todos os itens.
- 272 de 272 itens do discover têm `origin=GOOGLE`.
- Rede não desce: “Méqui 1000” em 4º no discover e no nearby de São Paulo.
- Zona turística não desce: “Fonte do Amor Eterno” em 28º e “Expogramado” em 53º no discover de Gramado.
- Tipo que não é visita entra: em Porto Alegre, 29 de 40 itens são hotel, apartamento, condomínio, banco, tribunal, fórum e escola; em Canela, 39 de 60, com 2 motéis e “Lojas Colombo”.
- A própria cidade entra: “Gramado” em 1º, “Canela” em 2º, e também “São Paulo” e “Porto Alegre”.

Causas no código atual, conferidas em `develop` @`6fcf079`:

- `LocalPlaceSignals.hiddenSignal` / `valueSignal` devolvem 1 para qualquer lugar com categoria e `is_chain=false`, inclusive origem Google. A V26 gravou `is_chain=false` em toda linha herdada da V1.
- `LocalScoreCalculator.calculate` persiste score se qualquer sinal for > 0. Lugar Google com categoria ganha LocalScore. O sinal de hotspot também fica > 0 para quase todo lugar que não está em cima da zona (`1 - exp(-d/d0)`); zerar só `hidden`/`value` ainda deixa score persistível quando existir `tourist_hotspot`.
- `LocalRelevanceComparator` desempata por distância quando o score empata ou falta. Com score parecido em quase todo mundo, a lista vira distância. Hoje o grupo 1 mistura base própria e só-Google; se os dois ficarem sem score, o Google mais perto volta a ganhar.
- `DiscoverPlacesService` ordena pelo `local_score` e pelo `em_observacao` já gravados. Sem o `LocalScoreRecomputeJob` (plano free hiberna; #81), esses campos ficam nulos/false e a ordem cai de novo em distância.
- `GoogleFallbackTypes.matches` devolve `true` quando `placeType` vem vazio. Sem `placeType`, hotel, banco, escola e `locality` passam.
- `GET /v1/places` continua no `GetNearbyPlacesService`, que ordena por distância, id e `googlePlaceId`. A flag `voy.places.v2.nearby-enabled` existe no yaml (`false`) e **não é lida** por nenhum Java de produção. A #82 trata o contrato e a ordem do nearby; este plano não liga essa flag e não troca o comparador V1.

Verdade desejada depois desta correção, ainda com a base própria vazia (#81):

- Discover deixa de ser “só distância”: lugar com origem ou vínculo OSM, FSQ OS, Cadastur ou curador vem antes de lugar só-Google; rede e zona turística descem; tipo que não é visita e a própria cidade saem da lista, mesmo sem `placeType`.
- `is_local` continua prova de curador (#67). Origem aberta **não** vira `isLocal=true`.
- Nearby V1 mantém raio 5 km, paginação e ordem por distância (#82). Passa a aplicar o mesmo filtro de visita/cidade, para hotel, banco, escola e `locality` saírem também dessa lista.
- Nada disso pede lista manual por destino, curador preenchendo `is_chain`, coluna `is_admin` ou seed de curador.

## Flow

1. Cliente chama `GET /api/registration/v1/places/discover?latitude&longitude&radius&placeType&nextPageToken` com `Authorization: Bearer <API_ACCESS_TOKEN>` quando `REQUIRE_API_TOKEN=true`.
2. `PlaceController` → `DiscoverPlacesUseCase` → `DiscoverPlacesService`. Raio default 10 000 m. Parâmetro inválido continua 400/422 como hoje.
3. O service lê a base no raio, aplica `HardExclusionPolicy` (PENDING_REVIEW, absorvido, fechado, coordenada inválida) e o filtro de `placeType` já existente.
4. **Novo:** `VisitPlacePolicy` tira da lista o que não é lugar de visita e a própria cidade (`locality` e equivalentes), mesmo com `placeType` vazio. Sem `category` e sem `google_types` de visita, o lugar sai. Apartamento, condomínio e `real_estate_agency` saem junto com lodging. Nome igual a `place.city` sai mesmo sem linha em `destination` (São Paulo e Porto Alegre não estão no seed). Se o cliente pediu um `placeType` de visita, o filtro de tipo continua. Pedido explícito de tipo não-visita (`lodging`, `bank`, …) **não** reabre esses tipos no discover: a #80 pede que eles não entrem na lista.
5. **Novo:** para cada lugar restante, o service resolve proveniência (`origin` OSM/FSQ_OS/CADASTUR/CURATOR, ou vínculo nessas fontes em `place_source_link`), rede (`is_chain` **ou** `ChainPlaceDetector` no nome) e observação (flag gravada **ou** hotspot ao vivo **ou** tipo de atração/mirante/museu/parque temático, quando o lugar não é `is_local`). A proveniência resolvida fica só na visão do request: não grava `origin` nem coluna nova. LocalScore de ranking: lugar só-Google fica sem score persistível, inclusive com hotspot no destino; lugar da base própria ou `is_local` usa o score gravado ou, se o job ainda não rodou, o score calculado na hora com `LocalPlaceSignals` + hotspots do destino.
6. Ordena com `LocalRelevanceComparator` nesta chave, nesta ordem: grupo (`is_local` → base própria não observada → só-Google / demais sem proveniência própria, não observados → observação) → não-rede antes de rede → LocalScore (nulo por último) → distância. Página de 20, snapshot e fallback Google seguem o fluxo atual. Resultado de último recurso também passa por `VisitPlacePolicy` e entra **depois** da base própria.
7. Resposta: 200 com itens; 204 se a 1ª página ficar vazia depois dos filtros; token inválido no mapeamento já existente.
8. Cliente chama `GET /v1/places` (nearby V1). `GetNearbyPlacesService` continua ordenando por distância. **Novo:** o mesmo `VisitPlacePolicy` entra junto das exclusões duras, **antes** de `normalizePlace` (hoje esse método descarta `origin`, `category`, `is_chain`, `is_local`). Contrato V1 (400, raio 5 km, token) não muda.
9. `LocalScoreRecomputeJob` passa a gravar score só quando há sinal de base própria ou curador. Lugar só-Google com categoria ou hotspot deixa de ganhar `local_score`. `hidden`/`value`/`hotspot` persistível de lugar só-Google ficam 0. Rede (`is_chain` ou detector) continua zerando `hidden`/`value`.

## Impact

**Muda**

- Discover ordena por proveniência local, rede, LocalScore e só então distância.
- Discover e nearby deixam de listar hotel, motel, apartamento, condomínio, banco, tribunal, fórum, escola, loja de departamento e a própria cidade, mesmo sem `placeType`.
- Lugar só-Google deixa de receber LocalScore por categoria **ou** por distância a hotspot.
- `inObservation` na resposta do discover passa a refletir zona turística mesmo antes do job de recompute, quando o tipo já denuncia atração.
- Rede desce no discover mesmo com `is_chain=false` na linha Google, via detector de nome global.

**Não muda**

- `is_local` só vira `true` por curadoria. First-party (saves, check-ins) continua fora do MVP.
- Fórmula de seis sinais, pesos 0,30/0,25/0,15/0,10/0,10/0,10, `localShare`/`saves` = 0, normalização ÷ 0,65.
- `is_chain` continua preenchido só na ingestão OSM/FSQ (#67, `7912610676`). Curadoria não grava `is_chain`. O detector de nome **não** persiste `is_chain`.
- Zonas `tourist_hotspot` continuam derivadas do OSM, sem lista manual nem seed.
- Contrato e ordem por distância de `GET /v1/places` (#82). Flag `voy.places.v2.nearby-enabled` permanece `false` e intocada.
- Ingestão OSM/FSQ/Cadastur, URIs de dados abertos, `VOY_JOBS_ENABLED`, disparo manual de job (#81).
- Dedup “Fonte do Amor Eterno” / “Eternal Love Fountain” (#95). Registro suspeito “Café da banca” e ranking da busca (#97, #94).
- `POST /v1/places/search`, `GET /v1/places/recommendations`, login, rate limit, senha.
- Schema: V1–V46 intactas. Sem migration, salvo se a implementação descobrir coluna nova — aí só `V47__<desc>.sql`, renumerada no merge.
- App mobile. Fallback Google como último recurso, quota, TTL 30 dias.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `DiscoverPlacesService` | **Editar** — filtrar visita/cidade; ranquear com proveniência, rede e observação ao vivo |
| `LocalPlaceSignals` | **Editar** — `hidden`/`value`/`hotspot` persistível só com proveniência de base própria ou `is_local`; rede (`is_chain` ou detector) continua 0; `inObservation` também por tipo de atração sem hotspot |
| `LocalScoreCalculator` | **Reuso** — a porta de persistência continua “algum sinal > 0”; Google só-cache deixa de produzir sinal persistível |
| `LocalScoreRecomputeJob` | **Editar** — resolve vínculos, usa os sinais novos; lugar só-Google perde score antigo mesmo com hotspot |
| `LocalRelevanceComparator` | **Editar** — grupos separados `is_local` / base própria / só-Google / observação; chave de rede; desempate por distância permanece |
| `HardExclusionPolicy` | **Reuso** — exclusões atuais intactas; visita/cidade ficam em política nova para não misturar com recommendations |
| `GoogleFallbackTypes` | **Reuso** do mapa OSM→Google; o `matches` com `placeType` vazio **não** vira o filtro de visita |
| `GoogleFallbackService` | **Editar** só o ponto em que o hit entra na página: passa por `VisitPlacePolicy` |
| `GetNearbyPlacesService` | **Editar** só o filtro de visita/cidade, antes de `normalizePlace`. Comparador de distância intacto |
| `PlaceSourceLinkRepository.findByPlaceIds` | **Reuso** — proveniência por vínculo quando `origin` ainda é GOOGLE após enriquecimento |
| `TouristHotspotRepository` | **Reuso** — observação ao vivo no discover |
| `Place` / `PlaceOrigin` / `PlaceSource` | **Reuso** |
| `VisitPlacePolicy` | **Criar** em `domain.service` |
| `ChainPlaceDetector` | **Criar** em `domain.service` — tokens globais de nome, sem gravar `is_chain` |
| `OwnBaseProvenance` (ou método em política existente) | **Criar** se não couber em `LocalPlaceSignals` — origem ou vínculo OSM/FSQ_OS/CADASTUR/CURATOR; visão só de request |
| Flyway | **Nenhuma** migration neste plano |
| `GetRecommendedPlacesService` / busca | **Intocado** |

Busca de reuso: já existem `LocalPlaceSignals`, `LocalScoreCalculator`, `LocalRelevanceComparator`, `HardExclusionPolicy`, `GoogleFallbackTypes`, `PlaceSourceLinkRepository`, `TouristHotspotRepository`. Não criar segundo LocalScore nem segundo comparador de discover.

## Surface

Contexto: `/api/registration`. Sem endpoint novo. Sem chave i18n nova.

| Método/path | Mudança de contrato |
| --- | --- |
| `GET /v1/places/discover` | Mesmos query params, 200/204/400/422. A **ordem** e o **conjunto** de itens mudam. Campos aditivos `origin`, `isLocal`, `lastResort`, `inObservation` permanecem. `isLocal` continua false sem curador. `inObservation` pode vir true para atração não local. |
| `GET /v1/places` | Contrato V1 igual (raio default 5 km, token, 400). Conjunto de itens perde não-visita e cidade. Ordem continua distância (#82). |
| Demais rotas | Sem mudança. |

Propriedades novas, todas com default no yaml, sem segredo:

```yaml
voy:
  places:
    ranking:
      chain-name-tokens: mcdonald,mcdonalds,mequi,burger king,bk,starbucks,subway,kfc,habib,giraffas,bobs,pizza hut,dominos,hard rock
```

A lista é global, igual para qualquer destino. Não é lista de hotspot nem preenchimento de `is_chain`. Tokens extras entram por config, sem deploy de destino novo.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo. Sem comentário nem javadoc de comportamento. Nenhum arquivo passa de 1000 linhas (`DiscoverPlacesService` tem 344; `GetNearbyPlacesService` tem 492; `GoogleFallbackService` tem 487).

**domain**

- `service/VisitPlacePolicy.java` — **criar**. Tipos Google e categorias OSM/Cadastur/FSQ que não são visita; lodging cobre hotel, motel, apartamento e condomínio; `real_estate_agency`; `locality` / `administrative_area` / `political` / `colloquial_area`; nome normalizado igual a `place.city` ou ao `destination.name` quando houver destino. Sem `category` e sem `google_types`, o lugar **não** entra na lista default. Um tipo de visita no mesmo lugar (ex.: `restaurant` + `lodging`) **mantém** o lugar. Breadcrumb FSQ (`Dining and Drinking > Restaurant > Fried Chicken Joint`) conta visita se qualquer segmento for tipo de visita; em breadcrumb, lodging vence. Acento em `Café` vira `cafe`. Não depende de seed por destino.
- `service/ChainPlaceDetector.java` — **criar**. Reusar `PlaceNameNormalizer`. Token de uma palavra casa palavra inteira (`bk` não pega `bank`). Token com espaço casa sequência de palavras (`hard rock`, `burger king`, `pizza hut`). Forma compacta sem espaço casa marca com apóstrofo depois da normalização (`mcdonalds` / `mcdonald` em `mcdonald s`; `dominos` em `domino s`; `bobs` em `bob s`). Não escreve `place.is_chain`. Lista global, sem token por destino.
- `service/LocalPlaceSignals.java` — **editar**. `hidden`/`value`/`hotspot` persistível exigem proveniência de base própria ou `is_local`. Sem isso, 0. Rede por `is_chain` ou `ChainPlaceDetector` zera `hidden`/`value`. `inObservation` vale com hotspot **ou** tipo atração/mirante/museu/parque temático em lugar não local, mesmo com lista de hotspot vazia.
- `service/LocalRelevanceComparator.java` — **editar**. Grupos: `is_local` → base própria não observada → só-Google (e demais sem proveniência própria) não observados → observação. Depois do grupo, não-rede antes de rede. Empate de score ainda desempata por distância. Base própria mais longe fica na frente de Google mais perto, mesmo com os dois sem score.
- `service/LocalFirstRanker.java` — **criar**. Helper de request: um `findByPlaceIds` e um load de hotspot por conjunto de candidatos; `DiscoverPlacesService` reusa isso no ranking ao vivo sem N+1.
- `service/DiscoverPlacesService.java` — **editar**. Aplicar `VisitPlacePolicy`; carregar vínculos e hotspots em lote via `LocalFirstRanker`; montar visão de ranking ao vivo (proveniência resolvida, rede, observação, score); fallback também filtrado.
- `service/GoogleFallbackService.java` — **editar**. Hit de último recurso passa por `VisitPlacePolicy` antes de entrar na página. Continua sem descobrir lugar novo por este filtro.
- `service/GetNearbyPlacesService.java` — **editar**. `VisitPlacePolicy` junto de `isHardExcluded`, no snapshot e nos hits Google, **antes** de `normalizePlace`. Comparador de distância intacto.
- `repository/PlaceSourceLinkRepository.java` — **reuso** de `findByPlaceIds`.

**infrastructure**

- `job/LocalScoreRecomputeJob.java` — **editar**. `signals` passa a receber proveniência resolvida; o job carrega vínculos com `findByPlaceIds`. Sem job novo. Sem mudar cron nem `VOY_JOBS_ENABLED`.
- `resources/application.yaml` — tokens de rede e, se preciso, lista de tipos não-visita. Sem URI, sem senha.

**application**

- Nenhum controller novo. `PlaceController` intocado, salvo OpenAPI se a descrição do discover precisar citar o filtro. Preferir não mexer no controller (arquivo com 528 linhas; #82/#84/#85/#86/#87 também podem tocá-lo).

**docs**

- `docs/changes/2026-12-31-local-first-ranking.md` — regra de ranking, filtro de visita, o que nearby não muda.

**testes** (Postgres real + Flyway, `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; H2, memória e Mockito sozinhos **não** fecham os critérios)

- `VisitPlacePolicyTest` — hotel, motel, apartamento/condomínio, banco, escola, tribunal, `locality` “Gramado”, loja; restaurante e café passam; `restaurant`+`lodging` passa; OSM `tourism=hotel` e `place=city` saem; linha sem tipo sai; nome “São Paulo” com `city=São Paulo` sai sem destino seed.
- `ChainPlaceDetectorTest` — “Méqui 1000”, “McDonald's”, “Domino's”, “Bob's”, “Hard Rock Cafe” batem; “Café Colonial” e “Bank” não batem; `bk` só como palavra.
- `LocalPlaceSignalsTest` (ou ampliar o teste do recompute) — Google com categoria e `is_chain=false` gera `hidden=0`/`value=0`/`hotspot=0` mesmo com hotspot; OSM com categoria gera `hidden`/`value` 1; rede OSM ou nome “McDonald's” gera 0; atração sem hotspot fica `inObservation`.
- `LocalScoreCalculatorTest` — permanece verde; Google sem sinal persistível continua sem score.
- `LocalRelevanceComparatorTest` — local, depois base própria, depois só-Google, depois observação; OSM sem score e mais longe vence Google sem score e mais perto; rede depois de não-rede no mesmo grupo; empate de score ainda desempata por distância.
- `DiscoverPlacesServiceTest` — unidade com portas mockadas: filtro e ordem. Não substitui o IT.
- `LocalFirstRankingHttpPostgresTest` — IT HTTP no schema Flyway: fixture com OSM mais longe e `local_score`/`em_observacao` nulos, Google mais perto, McDonald's Google com `is_chain=false`, hotel, “Gramado” `locality`, atração, hotspot no destino; discover devolve OSM antes do Google, OSM com `isLocal=false`, McDonald's depois do café independente, `is_chain` do McDonald's continua false, hotel/cidade ausentes, atração no fim com `inObservation=true`. Sem mock de repositório.
- `NearbyVisitFilterHttpPostgresTest` — IT HTTP: nearby V1 some hotel e `locality`; a ordem dos que restam continua distância; raio default 5 km e token inválido 400 permanecem.
- `LocalScoreRecomputeJobTest` — lugar só-Google com categoria antiga perde `local_score` no recompute, inclusive com hotspot gravado.
- ITs já existentes de discover/nearby (`DiscoverHttpPostgresTest`, `NearbyV2V1HttpPostgresTest`, `HardExclusionListsTest`) continuam verdes; `NearbyV2HttpPostgresFixture.insertPlace` e fixtures que hoje inserem lugar sem tipo de visita ganham `category`/`google_types` de visita quando o teste espera o item na lista. `DiscoverHttpPostgresTest` tem 923 linhas: só ajuste de fixture, sem inchá-lo além de 1000.
- `ArchitectureFitnessTest` verde.
- `./mvnw clean verify` verde.

**fora do Landing**

- Ligar `voy.places.v2.nearby-enabled` ou fazer nearby ordenar por LocalScore (#82).
- Configurar `VOY_OPENDATA_*`, acordar o Render, endpoint de disparo de job (#81).
- Dedup por endereço/nome traduzido (#95).
- Investigar “Café da banca”, mínimo de avaliações, ranking de `POST /v1/places/search` (#97).
- Edição de V1–V46. Segredo em código ou migration.
- Lista manual de hotspot, curador gravando `is_chain`, `is_admin`, seed de curador.

## Criteria

1. No discover, lugar com `origin` OSM, FSQ_OS, CADASTUR ou CURATOR, ou com vínculo `place_source_link` nessas fontes, aparece antes de lugar só-Google no mesmo raio, mesmo quando o Google está mais perto e mesmo quando os dois estão sem `local_score`.
2. `is_local` continua false sem curadoria. Origem OSM/FSQ/Cadastur **não** marca `isLocal=true`. Lugar com `is_local=true` continua no primeiro grupo.
3. Lugar só-Google com categoria e `is_chain=false` não ganha LocalScore persistível. `hidden`, `value` e o sinal de hotspot persistível ficam 0, mesmo com `tourist_hotspot` no destino. O recompute limpa `local_score` antigo desse lugar.
4. Lugar da base própria com categoria e sem rede continua com `hidden`/`value` 1. Rede (`is_chain=true` **ou** detector de nome) zera `hidden`/`value` e desce no ranking do discover em relação a um independente do mesmo grupo.
5. “Méqui 1000” / “McDonald's” / “Hard Rock Cafe” descem no discover mesmo com `is_chain=false` gravado. O detector casa nome normalizado com apóstrofo (`mcdonald s`, `domino s`) e não persiste `is_chain`. A lista é global e não depende de destino.
6. Atração, mirante, museu ou parque temático não local entra no grupo de observação do discover (`inObservation=true` na resposta) e fica depois dos demais, inclusive da base própria e do só-Google, mesmo sem linha em `tourist_hotspot` e mesmo sem o job de recompute ter rodado.
7. Sem `placeType`, discover e nearby não devolvem lodging/hotel/motel/apartamento/condomínio, banco, escola, tribunal/fórum, loja de departamento nem `locality`/cidade. Linha sem `category` e sem `google_types` também sai. Restaurante, café, bar e atração continuam elegíveis, inclusive restaurante FSQ cujo `category` é breadcrumb (`Dining and Drinking > Restaurant > …`).
8. A própria cidade (“Gramado”, “Canela”, “São Paulo”, “Porto Alegre”) não entra no discover nem no nearby quando o tipo ou o nome denunciam `locality`/cidade. O filtro usa `place.city` e os tipos; não exige linha em `destination` (o seed atual só tem Gramado e Canela, com nome `Gramado e Canela`).
9. Discover continua com raio default 10 km, distância como filtro duro, fallback Google só com página incompleta, falha/quota → 200 com o banco. Nearby V1 continua raio default 5 km, ordem por distância e token 400.
10. Ranking do discover não depende de `local_score`/`em_observacao` já gravados: com esses campos nulos/false, a ordem e o `inObservation` da resposta ainda cumprem 1, 4 e 6.
11. Nenhuma migration V1–V46 é editada. Este plano não exige V47. Se a implementação criar migration, o nome é `V47__<desc>.sql`, sem segredo, e será renumerada no merge.
12. Testes da issue rodam contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde. `ArchitectureFitnessTest` verde.
13. Código novo ou editado não traz comentário nem javadoc de comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
14. Este trabalho não configura dados abertos, não liga jobs, não altera o comparador de distância do nearby, não resolve dedup nem o registro suspeito da busca.

## Sobreposição com irmãs

| Issue | O que é dela | O que a #80 faz | Arquivo compartilhado |
| --- | --- | --- | --- |
| #81 base própria vazia | URIs, jobs, hibernação do free | Não ingere dado aberto. Ranking funciona no cache Google atual e melhora quando a #81 encher a base | `LocalScoreRecomputeJob` (só a regra de score) |
| #82 nearby ranking | Nearby ordenar por relevância local; flag `nearby-enabled` | Nearby só ganha o filtro de visita/cidade. Ordem por distância permanece. A flag **não é lida** pelo Java atual | `GetNearbyPlacesService` |
| #95 duplicata Fonte / Eternal Love | Dedup por nome diferente | Não funde. A atração só desce para observação | `DiscoverPlacesService` (filtro/ordem) |
| #97 “Café da banca” | Busca, nota, registro suspeito | Fora. Busca intocada | nenhum, se a busca não for editada |
| #84–#87, #90, #93, #98 | Detalhe, recommendations, foto | Fora | evitar `PlaceController` |
| #94 página 2 da busca | Paginação da busca | Fora | `SearchPlaces*` intocado |

Ordem de merge sugerida: #80 pode entrar antes da #81; o discover deixa de parecer “só Google por distância” mesmo com a base vazia, porque hotel/cidade saem e rede/atração descem. A #82, se mudar o comparador do nearby, deve reusar `LocalRelevanceComparator` já ajustado aqui. A #81, ao gravar OSM, passa a alimentar o grupo de base própria sem mudar esta regra.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções, a recomendação e o valor **adotado**. O implementador segue o adotado.

### D1. O que conta como “local” no ranking

- A. Só `is_local=true` (prova de curador), como o campo da #67.
- B. Proveniência de base própria (origem ou vínculo OSM, FSQ OS, Cadastur, curador) sobe no ranking; `is_local` continua só curador.
- C. Marcar `is_local=true` para qualquer origem aberta.

**Adotado: B.** A #80 pede vínculo OSM/FSQ/Cadastur/curador na frente. A #67 reserva `is_local` ao curador. First-party continua fora do MVP. Com a base vazia (#81), o discover ainda não mostra `isLocal=true`; a ordem passa a separar base própria de só-Google assim que a base existir, e o filtro/rebaixamento já vale no cache Google.

### D2. Nearby (`GET /v1/places`) nesta issue

- A. Trocar o comparador do nearby para `LocalRelevanceComparator` e ligar a flag.
- B. Nearby só aplica `VisitPlacePolicy`. Ordem por distância e contrato V1 ficam. Ranking local do nearby é a #82.
- C. Não tocar no nearby.

**Adotado: B.** A #80 reproduz nearby e pede que tipo que não é visita saia da lista. A ordem local-first do nearby é o título da #82. Trocar o comparador aqui colide com essa irmã e com o contrato V1 da #67 (raio 5 km, paginação). A flag `nearby-enabled` hoje não é lida pelo Java; ligá-la não é correção desta issue.

### D3. Score e observação ao vivo no discover

- A. Continuar lendo só `local_score` e `em_observacao` gravados pelo job.
- B. No request do discover, calcular grupo, rede, observação e score de ranking a partir da linha, dos vínculos e dos hotspots. O job continua atualizando as colunas.
- C. Recusar discover até o job ter rodado.

**Adotado: B.** O QA mostrou `inObservation=false` e ordem por distância com jobs provavelmente parados no free (#81). A regra local-first não pode depender de o job ter rodado naquela madrugada. C viola o produto. A deixa o bug vivo até a #81.

### D4. Lugar só-Google e LocalScore

- A. Manter `hidden`/`value` = 1 para qualquer lugar com categoria.
- B. `hidden`/`value`/`hotspot` persistível só com proveniência de base própria ou curador. Google com categoria ou longe de hotspot não gera score.
- C. Apagar `local_score` de toda linha Google numa migration.

**Adotado: B.** Corrige a causa citada na issue sem migration. Zerar só `hidden`/`value` não basta: `LocalScoreCalculator` persiste se o hotspot for > 0, e isso vale para quase todo lugar fora do ponto exato da zona. C seria V47 desnecessária: o recompute e o ranking ao vivo já ignoram esse score. Rating e volume do Google continuam fora da fórmula (#67).

### D5. Rede quando `is_chain` está false no cache Google

- A. Rebaixar só `is_chain=true` e esperar a #81 gravar `brand`/`chains`.
- B. Ranking trata como rede se `is_chain` **ou** o nome contém token global (`mcdonald`, `mequi`, `hard rock`, …). Não grava `is_chain`.
- C. Curador marca rede. **Rejeitado de antemão.**

**Adotado: B.** A produção do QA é quase só Google, com `is_chain=false` herdado da V26. Esperar a #81 deixa “Méqui 1000” em 4º. A lista é global, não por destino, e não substitui a ingestão: quando o OSM gravar `is_chain`, o campo continua mandando. O casamento usa `PlaceNameNormalizer` (apóstrofo vira espaço) e palavra inteira, para `mcdonalds` pegar “McDonald's” e `bk` não pegar “Bank”. Sem lista de hotspot e sem curador preenchendo rede.

### D6. Zona turística sem `tourist_hotspot` derivado

- A. Observação só com zona OSM já derivada.
- B. Além da zona, tipo atração/mirante/museu/parque temático em lugar não local conta como observação no ranking do discover.
- C. Excluir atração da lista.

**Adotado: B.** A #67 manda “em observação” para o fim, não para fora. Sem OSM (#81) não há zona derivada, e “Fonte do Amor Eterno” / “Expogramado” sobem. C contradiz a #67. Lista manual de hotspot continua rejeitada.

### D7. Filtro de tipo sem `placeType`

- A. Manter `GoogleFallbackTypes.matches` = true quando o tipo vem vazio.
- B. `VisitPlacePolicy` exclui não-visita e cidade no discover e no nearby, mesmo sem `placeType`. Tipo de visita no mesmo lugar preserva o item. Pedido explícito de `lodging`/`bank`/… **não** recoloca esses tipos no discover.
- C. Excluir não-visita só no discover.

**Adotado: B.** A issue pede o filtro mesmo sem `placeType`, e o QA viu o lixo também no nearby, inclusive apartamento e condomínio. `HardExclusionPolicy` fica com as exclusões da #67 para recommendations não perder patrocinado de hotel sem essa issue pedir. Cadastur `lodging` (pousada) sai do discover/nearby default, alinhado ao QA que tirou hotel e motel. Linha sem tipo sai da lista default: sem isso hotel sem `google_types` continuaria no cache.

### D8. Migration

- A. V47 para zerar score Google / criar coluna de ranking.
- B. Sem migration. Ranking ao vivo + recompute.
- C. Editar V26/V30. **Proibido.**

**Adotado: B.** O schema atual já tem `origin`, `is_chain`, `category`, `google_types`, `local_score`, `em_observacao` e `place_source_link`.

### D9. Busca por nome

- A. Aplicar o mesmo ranking e filtro em `POST /v1/places/search` (o QA citou McDonald's em 21º na busca “cafe”).
- B. Busca fora desta issue.

**Adotado: B.** O resultado esperado da #80 fala em discover e nearby. Busca tem irmãs próprias (#92, #94, #97).

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Encher a base própria, jobs, URIs, plano Render (#81).
- Ordenação local-first do nearby e a flag `nearby-enabled` (#82).
- Dedup de nomes traduzidos (#95). Registro suspeito e ranking da busca (#97).
- First-party, lista manual de hotspot, curador gravando `is_chain`, `is_admin`, seed de curador.
- Pull request, merge, comentário em issue.

## Próximo passo

Implementação do Landing numa sessão seguinte. Esta conferência independente só fecha gaps do plano e dos checks. Depois `/speckit.verify` numa sessão que não escreveu o código. Sem PR.
