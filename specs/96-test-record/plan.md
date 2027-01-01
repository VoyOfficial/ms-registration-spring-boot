# Registro de teste em produção: Space Adventure Canela (Issue #96)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria) + Decisões acordadas.
> Base: issue #96, QA de 31/12/2026 contra produção no Render, `develop` @ `6fcf079`.
> Branch: `fix/96-test-record`. Slug: `specs/96-test-record/`.
> Feedforward: Work Item `ISSUE-96` não existia. Sessão anterior desta issue: não achou. Parent: nenhum. Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`. Grafo `.graphify/GRAPH_REPORT.md` ausente.
> Marlon pediu execução autônoma: cada decisão aberta lista opções, a recomendação foi adotada e registrada abaixo.
> Irmãs #80–#99 correm em paralelo. Esta entrega não implementa #84 nem #97.
> Lean-checks independente em `b596124`: gaps de prova, guard, FK e overlap #84 fechados neste arquivo e em `checks.md`. Sem código de produção nesta conferência.

## Problem

Quem sofre: o app e qualquer cliente de `GET /v1/places/recommendations` em Gramado, Canela e, pelo raio da #93, Porto Alegre. O QA de 31/12/2026 viu `"Space Adventure Canela"` com `googlePlaceId` `ChIJSpaceAdvCanelaTest01` nas recomendações (3º em Gramado, 1º em Canela). O detalhe desse id falha.

Origem confirmada no código em `6fcf079`:

- **Seed Flyway de produção.** `V21__seed_default_recommended_places.sql` (linha 93) insere o lugar com o id sintético `ChIJSpaceAdvCanelaTest01`. Os outros dez ids do mesmo seed têm forma de Place ID do Google (`ChIJ` + payload). Este é o único com `Test` no identificador. O comentário da V21 diz que o seed existe para a integração remota/mobile validar recomendações sem insert manual (#50).
- **V22 só alonga a janela.** `V22__refresh_default_recommended_places.sql` (linha 24) inclui o mesmo id na lista dos 11 seeds e estende `end_recommendation` quando a janela ainda é início + 1 ano. Por isso o registro continua ativo em produção depois que a janela original da V21 venceria.
- **Não é teste escrevendo no banco compartilhado de produção.** Surefire usa H2 com Flyway desligado (`src/test/resources/application.yaml`). ITs usam `IT_DATASOURCE_*` em bancos locais (`voy_login_it`, `voy_nearby_v2_it`). `RecommendedPlacesIntegrationTest` grava o id via `RecommendedPlacesTestData` no H2 do teste, depois de `deleteAll`.
- **Não é insert manual em produção.** O SQL `src/test/resources/db/seed/recommended-places-issue-31.sql` contém o mesmo id e o comentário manda usar em Postgres local; Flyway já aplica a V21 em qualquer banco migrado, inclusive o do Render.

Verdade desejada: depois do Flyway, `registration.place` não tem `ChIJSpaceAdvCanelaTest01`. As recomendações de Gramado/Canela listam só os dez seeds reais da V21 (e patrocinados reais). V21 e V22 permanecem intactas. Fixture de teste com esse id pode continuar em `src/test`. Migration nova de produção não pode voltar a semear id com `Test`.

## Flow

1. Deploy (ou subida local) aplica Flyway até a última versão. V21 insere os 11 seeds, inclusive o id de teste. V22 pode alongar a janela desse id. A migration nova desta issue remove o registro.
2. Cliente chama `GET /api/registration/v1/places/recommendations?latitude=-29.3746&longitude=-50.8764` com `Authorization: Bearer <API_ACCESS_TOKEN>`.
3. `PlaceController` → `GetRecommendedPlacesUseCase` → `GetRecommendedPlacesService` lê `registration.place` por bounding box, filtra `status` e janela de datas, ordena por ranking e distância.
4. Com o registro apagado, a lista não contém `ChIJSpaceAdvCanelaTest01` nem o nome `Space Adventure Canela` vindo desse seed. Os outros dez seeds da V21 continuam elegíveis se a janela estiver aberta.
5. Nearby (`GET /v1/places`) e discover (`GET /v1/places/discover`) também leem `registration.place` sem filtrar `status`. Por isso a limpeza apaga a linha, em vez de só desligar a recomendação. Snapshot de discover que ainda cite o id interno ignora lugar ausente (`DiscoverPlacesService.pageFrozen`).
6. `GET /v1/places/{placeId}` hoje só consulta o Google (`GetPlaceDetailsService`). O id sintético continua falhando no Google. Abrir detalhe a partir da base local é a #84, fora deste plano.
7. Banco que já aplicou a migration nova: Flyway não reaplica V21. A migration nova é idempotente: se o id já não existe, não faz nada.

## Impact

**Muda**

- Produção e qualquer Postgres migrado deixam de ter o lugar `ChIJSpaceAdvCanelaTest01`.
- Recomendações, nearby e discover deixam de devolver esse registro.
- Entra uma migration Flyway nova (V47 se ainda for a próxima livre; renumerar antes do merge se outra irmã ocupar V47).
- Teste de prevenção impede seed Flyway novo com `googlePlaceId` contendo `Test`.

**Não muda**

- V1–V46. V21 e V22 não são editadas.
- Os outros dez seeds da V21 (ids com forma real).
- Contrato HTTP de recomendações: 200/404/400 atuais, paginação, ranking, expansão de raio (#93, #90, #85, #87).
- `GetPlaceDetailsService` e o 404/422 da #84.
- Busca e o registro `"Café da banca"` da #97.
- Fotos vazias do seed (#98): `principal_photo` continua `''` nos dez restantes.
- Fixtures em `src/test` (`RecommendedPlacesTestData`, `recommended-places-issue-31.sql`, testes Mockito/H2 que citam o id).
- Exemplos OpenAPI que usam o nome `Space Adventure Canela` com outro `googlePlaceId`.
- App mobile.

**Sobreposição com irmãs**

- **#84** (detalhe só no Google): o QA cita que o detalhe de `ChIJSpaceAdvCanelaTest01` falha. Esta issue tira o id da lista. Não altera `GET /v1/places/{placeId}`. Os outros recomendados da V21 continuam 404 no detalhe até a #84. Testes de detalhe da #84 que consultam `ChIJSpaceAdvCanelaTest01` no Postgres migrado só valem enquanto essa linha existir. Depois desta limpeza a linha some; a #84 não pode exigir o seed sintético no banco Flyway. Esta issue não edita testes nem serviço da #84.
- **#97** (`Café da banca`): outro registro, outro endpoint (`POST /v1/places/search`). Sem arquivo em comum obrigatório.
- **#93 / #90 / #85 / #87 / #86**: mesmo `GET /v1/places/recommendations` e `GetRecommendedPlacesService`. Esta issue não edita esse serviço.
- **#98**: 11/11 recomendações sem foto; depois desta limpeza restam 10 seeds, ainda sem foto.
- **#80 / #81 / #82**: discover/nearby e base própria. O seed V21 aparece nessas listas enquanto a linha existir; apagar a linha basta para este id.
- Qualquer irmã que adicione Flyway: a versão desta migration é a próxima livre no momento do merge, não um número fixo se V47 já tiver dono.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `V21__seed_default_recommended_places.sql` | **Intocado** — origem do registro |
| `V22__refresh_default_recommended_places.sql` | **Intocado** — só cita o id |
| Flyway `V47__remove_space_adventure_canela_test_place.sql` (ou próxima livre) | **Criar** — DELETE idempotente + dependentes |
| `registration.place` | **Dado** — remove a linha do id de teste |
| `place_source_link`, `place_photos`, `user_saved_places`, `place_curation`, `place_dedup_candidate`, `place_tripadvisor_mapping`, `merged_into_id` | **Dado** — a migration nova limpa FKs sem `ON DELETE CASCADE` antes do DELETE; `place_dedup_candidate` também perde linhas por `place_low_id` / `place_high_id` |
| `GetRecommendedPlacesService` / `PlaceController` | **Reuso** — sem edição |
| `GetPlaceDetailsService` | **Intocado** — #84 |
| `RecommendedPlacesTestData` e seed SQL de teste | **Intocado** — fixture local |
| `NearbyV2PostgresSupport` | **Reuso** — IT Postgres + Flyway |
| Teste de migration da versão nova | **Criar** — Postgres real, Surefire `*Test` |
| Teste HTTP de recomendações, nearby e discover | **Criar** — Postgres real + MockMvc |
| Teste de prevenção em `db/migration` | **Criar** — falha se SQL de produção inserir id com `Test` |

Busca de reuso: não há rotina de limpeza de seed. O padrão local é migration Flyway nova + teste que aplica SQL no Postgres (`V2SchemaMigrationTest`, `PlaceSourceLinkMigrationTest`, `NearbyV2PostgresSupport`). `RefreshDefaultRecommendedPlacesMigrationTest` usa H2 e **não** fecha esta issue.

## Surface

Contrato externo: **nenhum**. Mesmo `GET /api/registration/v1/places/recommendations`. A lista deixa de incluir o lugar de teste. Sem chave i18n nova. Sem mudança de status HTTP.

## Landing

Só o que a implementação cria ou edita. Esta sessão de plano **não** edita `src/`.

**infrastructure / Flyway**

- `src/main/resources/db/migration/V47__remove_space_adventure_canela_test_place.sql` (renumerar antes do merge se V47 já existir em `develop`)

SQL previsto, idempotente, Postgres real (o repositório não pina versão 18; `docker-compose` usa `postgres:alpine`):

1. Sempre apagar só o vínculo `GOOGLE`/`ChIJSpaceAdvCanelaTest01` e zerar esse `google_place_id` em qualquer linha. Nunca apagar, desfundir nem reatribuir um lugar real ou os dependentes dele.
2. Montar a árvore de merge a partir de quem segura o id de teste, andando `merged_into_id` como a V44. A seed é a linha com a identidade gravada pela V21: `origin = GOOGLE`, nome, endereço, cidade, latitude e longitude da inserção. O merge não copia esses campos para o sobrevivente. `start_recommendation` não identifica a seed, porque os outros seeds da V21 e os patrocinados também o têm. A raiz que segura o id de teste também é a seed quando não absorveu ninguém, inclusive se nome ou endereço mudaram. Se a raiz e uma linha absorvida têm a mesma identidade V21, não escolher. Se o detentor é outra linha, a seed absorvida só entra quando a identidade V21 é única; se a identidade derivou e há um único candidato GOOGLE absorvido sem id, esse candidato é a seed. Se não for única, não escolher: só limpar o id e o vínculo de teste.
3. Apagar a linha seed só quando ela ainda segura o id de teste, não está absorvida, não tem filho e não tem `place_source_link` além do Google de teste. Aí somem também os dependentes da própria seed (curadoria, Tripadvisor, dedup, fotos, saves).
4. Nos casos ambíguos — cadeia de merge, vários filhos, seed absorvida com drift, seed fundida que ainda guarda o id, Tripadvisor da própria seed — não apagar a seed e não mover vínculo nem Tripadvisor. Aposentar a seed (`status = false`, janela limpa, `visibility = PENDING_REVIEW`). Se a seed for a raiz, soltar `merged_into_id` só dos filhos diretos, para eles voltarem a aparecer com os vínculos que já estão neles.
5. Se quem segura o id de teste não é o seed, a linha real permanece publicada. O seed absorvido, quando identificado, é aposentado e permanece absorvido e oculto.
6. Não inserir substituto. Não atualizar os outros dez seeds. Não editar V21/V22. Idempotente.

**testes** (Postgres real + Flyway, `IT_DATASOURCE_*` / `NearbyV2PostgresSupport`; H2 e Mockito sozinhos não fecham). Classes `*Test` desta issue rodam no Surefire, como `PlaceSourceLinkMigrationTest` e `DiscoverHttpPostgresTest`. Failsafe só pega `*IT`.

- `RemoveSpaceAdventureCanelaTestPlaceMigrationTest` — `recreateEmpty` + `migrateTo("46")` (ou a versão imediatamente anterior à migration desta issue). Nesse ponto a V27 já criou `place_source_link` GOOGLE do id sintético. Caso sem merge: inserir também `place_curation`, `place_tripadvisor_mapping`, `place_dedup_candidate`, `place_photos`, `user_saved_places` e um `merged_into_id` apontando para o lugar. Migrar até a versão nova: zero linhas com o id de teste; os dez ids reais da V21 permanecem; filhos e `merged_into_id` limpos; o DELETE não quebra FK. Caso com merge: seed V21 absorvido por um lugar real sem Google id; o sobrevivente fica com `ChIJSpaceAdvCanelaTest01`. Depois da migration o sobrevivente continua com o próprio nome, endereço, foto e vínculo OSM, sem o id de teste; a seed absorvida fica aposentada. Caso seed sobrevivente: um lugar real absorvido no seed; depois da V47 o filho está solto e a seed aposentada, sem mover OSM nem Tripadvisor. Dois filhos conservam cada um o próprio OSM e Tripadvisor. A Tripadvisor `ta-96` da seed não vai para o filho. Filho `GOOGLE` sem `google_place_id` absorvido na seed: a seed é aposentada, o filho é solto e Space Adventure Canela sai das listas. Cadeia seed → mid → root e seed → Fonte → root mantêm as linhas reais. Seed absorvida que ainda segura o id de teste é aposentada e o sobrevivente real permanece. Seed absorvida com campos alterados e sobrevivente real: o sobrevivente permanece com o próprio OSM. Caso drift: seed com nome/endereço alterados que ainda segura o id de teste some. Sobrevivente GOOGLE que herdou o id de teste permanece, sem o id. Reexecutar o SQL da migration nova (Flyway não reaplica arquivo já no histórico) e conferir que a segunda passagem não falha.
- `RemoveSpaceAdventureCanelaTestPlaceHttpPostgresTest` — `recreateAndMigrate` no Postgres Flyway. `GET /v1/places/recommendations`, `GET /v1/places` e `GET /v1/places/discover` em Gramado (`latitude=-29.3746`, `longitude=-50.8764`) não devolvem `ChIJSpaceAdvCanelaTest01`. Snapshot de discover que ainda cite o id interno não recoloca o lugar (`pageFrozen` ignora id ausente).
- `FlywayMigrationTestPlaceIdGuardTest` (Surefire) — lê `src/main/resources/db/migration/*.sql` e falha se algum arquivo com versão > 46 **inserir** `google_place_id` contendo `Test`. A migration de limpeza pode citar `ChIJSpaceAdvCanelaTest01` no `DELETE`/`WHERE`. V21 e V22 continuam contendo o id histórico; o guard não exige reescrevê-las.
- Ajuste pontual se algum teste Flyway passar a contar 11 seeds da V21: esperar 10 e ausência do id de teste. Contagens relativas (`before`/`after`) não mudam.
- `./mvnw clean verify` verde

**docs desta sessão de plano**

- `specs/96-test-record/plan.md`
- `specs/96-test-record/checks.md`
- `docs/obsidian/Work Items/Bugs/ISSUE-96.md`
- `docs/obsidian/Sessions/2026-12-31-issue-96-lean-plan.md`
- `docs/obsidian/Sessions/2026-12-31-issue-96-lean-checks.md`
- `docs/obsidian/CURRENT_WORK.md`

**fora do Landing**

- Edição de V1–V46
- `GetRecommendedPlacesService`, `GetPlaceDetailsService`, nearby, discover, search
- Troca do id sintético por um Place ID real do Space Adventure
- Limpeza das fixtures `src/test`
- Reescrita de exemplos OpenAPI
- Issues #84, #97 e demais irmãs
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Pull request, merge, comentário no GitHub

## Criteria

1. A origem do registro em produção é o seed Flyway `V21` (linha 93), reforçado pela janela da `V22` (linha 24). Não é insert de teste no banco de produção nem insert manual no Render.
2. V1–V46, inclusive V21 e V22, permanecem byte a byte iguais às de `develop` @ `6fcf079`. A limpeza entra só numa migration nova.
3. Depois do Flyway até a migration nova, `registration.place` não tem `google_place_id = 'ChIJSpaceAdvCanelaTest01'`. Os dez outros ids da V21 continuam presentes. A seed é a linha com a identidade V21 que o merge não copia para o sobrevivente. `start_recommendation` sozinho não identifica a seed.
4. A migration nova é idempotente. Apaga a seed só quando ela ainda segura o id de teste, não está absorvida, não tem filho e não tem vínculo real. Nos casos ambíguos aposenta a seed, solta só os filhos diretos da seed raiz e não move vínculo nem Tripadvisor. Nunca apaga lugar real. A prova migra até a versão anterior e reexecuta o SQL na segunda passagem.
5. `GET /v1/places/recommendations` em Gramado (`latitude=-29.3746`, `longitude=-50.8764`) num Postgres migrado até a versão nova não devolve `ChIJSpaceAdvCanelaTest01`. A prova é HTTP nesse banco, não só SQL.
6. Nearby (`GET /v1/places`) e discover (`GET /v1/places/discover`) no mesmo banco não devolvem esse id. `status = false` sozinho não seria suficiente, porque essas listas não filtram `status`. Snapshot de discover que cite o id interno ignora lugar ausente.
7. Fixture de teste em `src/test` pode continuar usando o id sintético. Produção não lê `src/test/resources`.
8. Migration Flyway com versão maior que 46 não insere `google_place_id` contendo `Test`. Citar o id histórico num `DELETE` de limpeza é permitido.
9. Esta issue não altera `GET /v1/places/{placeId}` (#84) nem `POST /v1/places/search` (#97). Testes de detalhe da #84 que usam `ChIJSpaceAdvCanelaTest01` só valem enquanto a linha existir; esta issue não edita esses testes.
10. Testes de migration e HTTP desta issue rodam contra Postgres real migrado pelo Flyway (`IT_DATASOURCE_*` / `NearbyV2PostgresSupport`). H2, Mockito ou repositório em memória sozinhos não fecham o critério.
11. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
12. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
13. Se um lugar real sem Google id absorveu o seed e herdou `ChIJSpaceAdvCanelaTest01`, a migration mantém o sobrevivente e os dados dele, zera esse `google_place_id`, remove só o vínculo Google de teste e aposenta a seed absorvida. Nunca apaga o sobrevivente real.
14. Se o seed V21 absorveu um ou mais lugares reais, inclusive um filho `GOOGLE` sem `google_place_id`, a V47 não apaga a seed, não move OSM nem Tripadvisor, aposenta a seed e solta os filhos diretos. Cada filho conserva os dependentes que já estavam nele. A Tripadvisor da própria seed não é copiada para o filho. Space Adventure Canela não permanece publicada.
15. Cadeias seed → mid → root e seed → Fonte → root mantêm mid, Fonte e root. Um seed absorvido que ainda segura o id de teste é aposentado, sem apagar o sobrevivente. Seed absorvida com campos alterados não faz a V47 apagar o sobrevivente real.
16. Um sobrevivente GOOGLE que só herdou `ChIJSpaceAdvCanelaTest01` permanece publicado e sem o id de teste.
17. Um lugar GOOGLE recomendado, sem Google id, que absorveu a seed e herdou o id de teste, permanece publicado; a seed fica oculta e Space Adventure Canela não volta a ser publicada.
18. A Fonte sem Google id que absorveu a seed e herdou o id de teste permanece publicada; a seed fica oculta.

## Decisões acordadas

Marlon pediu plano autônomo. Cada item abaixo foi decidido nesta sessão; a recomendação vale para a implementação.

### A. Apagar, desativar ou trocar o id

1. `DELETE` da linha e dos dependentes.
2. Desativar: `status = false` e/ou encerrar a janela de recomendação (caminho citado na decisão 011).
3. Trocar `ChIJSpaceAdvCanelaTest01` por um Place ID real do Space Adventure Canela.

**Adotado: A1.** Nearby e discover não filtram `status`. Desativar tiraria o lugar das recomendações e o deixaria nas outras listas. Trocar o id exige Place ID verificado no Google e sai do escopo “registro de teste”. Os outros dez seeds da V21 cobrem Gramado/Canela.

### B. Como limpar FKs

1. A migration apaga filhos sem `ON DELETE CASCADE` e zera `merged_into_id`, depois apaga o lugar.
2. `DELETE` só em `place` e confiar no cascade.
3. Esconder com `visibility = PENDING_REVIEW`.

**Adotado: B1.** `place_source_link` (V27), `place_curation`, `place_dedup_candidate` e `place_tripadvisor_mapping` não cascateiam. A V27 cria link `GOOGLE` para todo `google_place_id`, inclusive o sintético. `place_low_id` / `place_high_id` não têm FK, mas a limpeza também apaga essas linhas. B2 quebra FK. B3 é outro filtro, não some o dado de teste.

### C. Prevenção para dado de teste não voltar a produção

1. Guard que falha se migration Flyway nova (versão > 46) semear `google_place_id` com `Test`; fixtures continuam só em `src/test`.
2. Filtro em runtime no `GetRecommendedPlacesService` excluindo ids com `Test`.
3. Guard + filtro em runtime.

**Adotado: C1.** A origem é o seed Flyway. Filtro em runtime mascara o dado e pode esconder id futuro mal nomeado. V21/V22 ficam como histórico aplicado. O guard falha em `INSERT` novo com `Test`, não na migration que apaga o id histórico.

### D. Fixtures de teste

1. Manter `ChIJSpaceAdvCanelaTest01` em `src/test`.
2. Renomear o id nas fixtures para um valor com forma real.
3. Tirar o lugar das fixtures.

**Adotado: D1.** O H2 do Surefire não é o banco de produção. ITs de Flyway/Postgres é que afirmam ausência do id. Mexer nas fixtures aumenta o diff sem mudar o Render.

### E. Número da migration

1. Escrever `V47__remove_space_adventure_canela_test_place.sql` agora; renumerar antes do merge se outra irmã ocupar V47.
2. Não escolher número até a implementação.
3. Versão timestamp.

**Adotado: E1.** Hoje a última versão em `develop` é V46. Irmãs #80–#99 podem adicionar Flyway em paralelo.

### F. Os outros dez seeds da V21

1. Remover só o id com `Test`.
2. Auditar os 11 ids no Google nesta issue.
3. Apagar o catálogo V21 inteiro.

**Adotado: F1.** O QA isolou este id. Os outros dez têm forma de Place ID real. Detalhe 404 dos recomendados é a #84.

### G. Snapshot de discover

1. Não mexer em `discover_snapshot`; `pageFrozen` ignora id ausente.
2. Apagar snapshots que citem o id interno.
3. Truncar `discover_snapshot`.

**Adotado: G1.** Snapshot é cache com TTL. Lugar ausente já é pulado. Truncar cache é efeito colateral desnecessário.

### H. Sobreposição #84 e #97

1. Esta issue só remove o registro de teste; #84 e #97 seguem nas próprias branches.
2. Esta issue também passa o detalhe a ler a base local.
3. Esta issue também trata `"Café da banca"`.

**Adotado: H1.** Pedido explícito de overlap. #84 muda `GetPlaceDetailsService`. #97 é outro registro na busca. Testes de detalhe da #84 que apontam para `ChIJSpaceAdvCanelaTest01` só fazem sentido enquanto a linha do seed existir.

## Fora de escopo

- Implementação, `/speckit.tasks`, `/speckit.lean-checks` de código, `/speckit.implement`.
- Pull request, merge, comentário em issue ou review.
- Editar migration já aplicada.
- Corrigir detalhe de lugar (#84), raio de recomendações (#93), fotos (#98), registro suspeito (#97).

## Próximo passo

Implementar o Landing numa sessão nova. `/speckit.verify` fica para quem não implementou o código. Sem pull request nesta conferência.
