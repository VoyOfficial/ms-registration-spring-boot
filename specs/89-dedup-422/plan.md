# Dedup resolve devolve 422 em erro de validação (Issue #89)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #89, QA de 31/12/2026 contra produção no Render, `develop` @`6fcf079`. Sem comentários na issue.
> Branch: `fix/89-dedup-422`. Slug: `specs/89-dedup-422/plan.md`.
> Feedforward: Work Item local `docs/obsidian/Work Items/Tasks/ISSUE-89.md` existe, mas descreve outra issue (`voy-app-react-native#89`, saved places). Não há sessão Obsidian desta GitHub #89. Parent: nenhum. `.graphify/GRAPH_REPORT.md` ausente. Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs #80–#99 correm em paralelo. A #88 (auth antes da validação) também pode tocar `ExceptionHandlerAdvice`. Este plano muda só o mapeamento 400→422 do path de dedup.

## Problem

Quem sofre: o admin que resolve pares de dedup e o cliente HTTP que trata validação de curadoria/admin como **422**. Hoje `POST /api/registration/v1/admin/places/dedup/{id}/resolve` com corpo `{}` (campo `decision` ausente) devolve **400** `Validation Error` com `errors.decision`. As rotas citadas na issue (`/v1/auth/login`, `/v1/users`, `/v1/admin/curators`, `/v1/curators/places`) devolvem **422** no mesmo tipo de falha de Bean Validation. O OpenAPI do próprio `PlaceDedupAdminController` já declara **422** para decisão inválida. `DedupDecisionInvalidException` (valor presente mas diferente de `MERGE` / `KEEP_SEPARATE`) já sai **422**. Só o `@Valid` do corpo cai no 400 padrão.

Causa: `ExceptionHandlerAdvice.UNPROCESSABLE_VALIDATION_PATHS` lista caminhos exatos e `usesUnprocessableValidation` ainda aceita o prefixo `/v1/curators/places/`. O path `/v1/admin/places/dedup/{id}/resolve` não entra em nenhum dos dois, então `MethodArgumentNotValidException` vira `HttpStatus.BAD_REQUEST`.

Verdade desejada: Bean Validation nesse POST devolve **422**, o mesmo `StandardError` (`error=Validation`, `message=Validation Error`, `errors.decision`), alinhado às outras rotas de autenticação/curadoria/admin da issue. O mapping do Tripadvisor já devolve 422 pelo prefixo `/v1/curators/places/` e permanece assim.

## Flow

1. Cliente chama `POST /api/registration/v1/admin/places/dedup/{id}/resolve` com `Authorization: Bearer <API_ACCESS_TOKEN>` quando `REQUIRE_API_TOKEN=true`, `X-User-Token` do admin e JSON `{ "decision": "MERGE" | "KEEP_SEPARATE" }`.
2. Token de API ausente continua **401** no `ApiAccessTokenFilter`, antes do controller.
3. `@RequestBody @Valid DedupResolveRequest`: `decision` com `@NotBlank`. Corpo `{}`, `decision` nulo, vazio ou só espaço → `MethodArgumentNotValidException`.
4. `ExceptionHandlerAdvice.handleValidationError` monta o mapa `errors` como hoje. `usesUnprocessableValidation` passa a reconhecer o path de resolve (URI com ou sem o context-path `/api/registration`) e responde **422**. O corpo permanece `StandardError` com `errors.decision`.
5. Corpo válido segue `PlaceDedupAdminController.resolve` → `PlaceDedupResolveUseCase.resolve`. Sem usuário → **401**. Sem papel ADMIN → **403**. Candidato inexistente → **404**. Par já resolvido → **409**. Decisão fora de `MERGE`/`KEEP_SEPARATE` → **422** `dedup.decision.invalid`. Sucesso → **200** `DedupResolveResponse`.
6. A ordem atual (validação do corpo antes da checagem do JWT do usuário) fica como está. Sem `X-User-Token` e com corpo inválido, a resposta desta issue é **422**, não **401**. A #88 é quem troca essa ordem.

## Impact

**Muda**

- Bean Validation em `POST /v1/admin/places/dedup/{id}/resolve` passa de **400** para **422**.
- `usesUnprocessableValidation` reconhece o path de resolve, inclusive com context-path de produção.

**Não muda**

- 200 / 401 / 403 / 404 / 409 do resolve; 422 de `DedupDecisionInvalidException`.
- 422 já vigente em login, signup, criação de curador, `POST /v1/curators/places` e `PUT /v1/curators/places/{placeId}/tripadvisor-mapping`.
- 400 de Bean Validation em `POST /v1/places` (recomendação patrocinada) e nos demais paths fora da lista.
- Ordem autenticação vs validação (#88).
- Schema: nenhuma migration. V1–V46 intactas. Sem V47.
- `PlaceDedupResolveService`, `DedupResolveRequest`, repositórios, jobs de dedup.

**Overlap com irmãs**

- #88: mesmo `ExceptionHandlerAdvice`. Esta branch só altera o reconhecimento do path de dedup em `usesUnprocessableValidation`. Não reordena filtro JWT, não introduz interceptor, não muda 401/403.
- #80–#87 e #90–#99: sem overlap de contrato neste POST.
- Quem mergear depois reconcilia o advice; o diff desta issue cabe em poucas linhas nesse arquivo (hoje 764 linhas, teto 1000).

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `ExceptionHandlerAdvice` / `usesUnprocessableValidation` / `UNPROCESSABLE_VALIDATION_PATHS` | **Editar** — incluir o path de resolve no critério de 422 |
| `PlaceDedupAdminController` | **Editar** — descrição OpenAPI 422 cobre corpo em branco e decisão inválida; assinatura intacta |
| `DedupResolveRequest` (`@NotBlank` em `decision`) | **Reuso** |
| `DedupDecisionInvalidException` + handler 422 | **Reuso** — decisão presente e inválida já é 422 |
| `StandardError` + `messages.properties` | **Reuso** — Bean Validation continua usando a mensagem do constraint (`must not be blank`) |
| `CuratorPlaceController` mapping Tripadvisor | **Reuso** — prefixo `/v1/curators/places/` já devolve 422; `TripadvisorMappingIT` já afirma isso |
| `PlaceDedupResolveUseCase` / `PlaceDedupResolveService` | **Intocado** |
| Flyway | **Nenhuma** migration nova |
| Tipo novo (UseCase, Service, Validator, filtro) | **Não criar** |

Busca de reuso: o 422 de validação já existe no advice. O furo é só o path de dedup fora da lista e fora do prefixo de curadoria. Não há segundo mecanismo de status por rota.

## Surface

Contexto: `/api/registration`.

**`POST /v1/admin/places/dedup/{id}/resolve`**

| Status | Quando | Corpo |
| --- | --- | --- |
| 200 | Admin autenticado, par pendente, `MERGE` ou `KEEP_SEPARATE` | `DedupResolveResponse` |
| 401 | API token ausente, ou JWT de usuário ausente/inválido **depois** de um corpo válido | `StandardError` |
| 403 | JWT válido sem papel ADMIN, corpo válido | `StandardError`, `error.auth.forbidden` |
| 404 | Candidato inexistente | `StandardError`, `dedup.candidate.not.found` |
| 409 | Par já resolvido | `StandardError`, `dedup.already.resolved` |
| 422 | Corpo inválido (`decision` ausente/em branco) **ou** decisão diferente de `MERGE`/`KEEP_SEPARATE` | Validação: `StandardError` `Validation` / `Validation Error` / `errors.decision`. Domínio: `dedup.decision.invalid`. |

Reprodução da issue (`POST /api/registration/v1/admin/places/dedup/999999999/resolve`, `{}`, API token, sem `X-User-Token`) passa a **422** com `errors.decision`. Sem `X-User-Token`, o 422 de validação continua a sair antes do 401 até a #88.

i18n: nenhuma chave nova. `dedup.decision.invalid` permanece.

OpenAPI: o controller declara 422 com descrição de corpo em branco ou decisão inválida. `OpenApiDocsSmokeTest` exige `responses.422` em `/v1/admin/places/dedup/{id}/resolve`.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**application**

- `advice/ExceptionHandlerAdvice.java` — em `usesUnprocessableValidation`, depois de remover o prefixo `/api/registration` quando presente, tratar como 422 o path que começa com `/v1/admin/places/dedup/` e termina com `/resolve`. Manter a lista exata atual e o prefixo `/v1/curators/places/`. Sem handler novo, sem mudança de 401/403.

**docs**

- `docs/changes/2026-12-31-dedup-resolve-validation-422.md` — mudança de contrato HTTP (`.cursor/rules/documentation.mdc`)

**testes** (prova da issue contra Postgres real + Flyway, `NearbyV2PostgresSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham os critérios)

- `NearbyV2HttpPostgresFixture` — helpers `insertAdminUser` e `insertPendingDedupCandidate` para as provas #89 no Postgres Flyway, sem duplicar SQL de candidato/papel
- `DedupResolveValidationHttpPostgresTest` — classe dedicada das provas #89: admin com JWT: `{}`, `{"decision":""}` e `{"decision":" "}` → **422**, `$.status=422`, `$.error=Validation`, `$.message=Validation Error`, `$.errors.decision` preenchido. Reprodução da issue: `POST` MockMvc `/api/registration/v1/admin/places/dedup/999999999/resolve` com `.contextPath("/api/registration")`, corpo `{}`, **sem** `X-User-Token` → **422** e `$.path` igual a essa URI. `{"decision":"NOPE"}` continua **422** `dedup.decision.invalid`; candidato inexistente → **404**. Surefire (`*Test`), Postgres Flyway via `NearbyV2PostgresSupport`. MockMvc sem `.contextPath` deixa `requestURI` em `/v1/...`; a URI de produção só aparece no advice quando o teste passa o prefixo **e** `.contextPath("/api/registration")`.
- `ValidationErrorAssertions` — helper MockMvc compartilhado das asserts 422 de `decision` em branco, para as provas HTTP não repetirem o mesmo bloco
- `NearbyV2AdminHttpPostgresTest` — resolve `KEEP_SEPARATE` / segundo resolve **409** / 401 / 403 já cobertos permanecem
- `PlaceDedupAdminControllerTest` — corpo `{}` → **422**; o mesmo POST com URI `/api/registration/v1/admin/places/dedup/9/resolve` **e** `.contextPath("/api/registration")` → **422** (não substitui o IT). Sem `.contextPath`, o POST prefixado responde **404**, porque o controller está mapeado em `/v1/...`. A prova `prefixedUriWithoutContextPathReturns404` afirma esse 404.
- `CuratorPlaceControllerTest` — corpo `{}` em `POST /v1/curators/places` continua **422**
- `OpenApiDocsSmokeTest` — `responses.422` no POST de resolve, com descrição de corpo em branco ou decisão inválida
- `TripadvisorMappingIT` — mapping com `tripadvisorLocationId` vazio continua **422**
- `UserControllerTest` / `AdminCuratorControllerTest` / `AuthControllerTest` — 422 de validação intacto
- `PlaceControllerTest#dontShouldToRegistryRecommendationPlaceWhenToReceiveInvalidRequest` — `POST /v1/places` inválido continua **400**
- `ArchitectureFitnessTest` continua verde
- `./mvnw clean verify` verde

**fora do Landing**

- Qualquer filtro, interceptor ou reordenação de autenticação (#88)
- Inclusão do mapping Tripadvisor na lista (já coberto pelo prefixo)
- Troca global de todo `MethodArgumentNotValidException` para 422
- `PlaceDedupResolveService`, entidades, repositórios
- Edição de V1–V46; criação de V47
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Pull request, merge, comentário em issue

## Criteria

1. `POST /v1/admin/places/dedup/{id}/resolve` com corpo `{}` e admin autenticado responde **422**, `StandardError` com `error=Validation`, `message=Validation Error` e `errors.decision`. O mesmo vale para `decision` vazio ou só espaço. A reprodução da issue (`POST /api/registration/v1/admin/places/dedup/999999999/resolve`, corpo `{}`, sem `X-User-Token`) também responde **422**.
2. A URI de produção com context-path `/api/registration/v1/admin/places/dedup/{id}/resolve` também cai no 422 (o advice remove o prefixo antes de classificar). A prova MockMvc envia essa URI com `.contextPath("/api/registration")`; sem isso o dispatcher devolve 404 e o advice nem classifica o path.
3. Decisão presente e diferente de `MERGE` / `KEEP_SEPARATE` continua **422** com `dedup.decision.invalid`.
4. Resolve válido continua **200**; sem JWT com corpo válido continua **401**; não-admin continua **403**; candidato inexistente **404**; par já resolvido **409**.
5. Login, `POST /v1/users`, `POST /v1/admin/curators`, `POST /v1/curators/places` e `PUT /v1/curators/places/{placeId}/tripadvisor-mapping` continuam **422** em Bean Validation inválida.
6. `POST /v1/places` com corpo inválido continua **400**. Esta issue não padroniza todas as rotas.
7. Esta issue não altera a ordem autenticação vs validação. Sem `X-User-Token` e corpo inválido, o resolve devolve **422** (status de validação), não **401**. A #88 trata o 401.
8. OpenAPI do POST de resolve declara 422. `./mvnw clean verify` verde. A prova HTTP da issue roda contra Postgres migrado pelo Flyway, sem repositório em memória e sem Mockito como única prova.
9. Nenhuma migration V1–V46 é editada. Esta issue não adiciona V47.
10. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
11. O diff de `ExceptionHandlerAdvice` limita-se ao reconhecimento do path de dedup em `usesUnprocessableValidation`. Handlers de 401/403 e a lista/prefixo já existentes permanecem.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista as opções, a recomendação adotada e o registro. Criteria 1–11 assumem estes valores.

### A. Quais rotas passam a 422

Opções:

1. Só o path de resolve do dedup.
2. Dedup e também gravar o mapping do Tripadvisor na lista explícita.
3. Padronizar **todas** as rotas com `@Valid` para 422.

**Adotada: 1.** A issue pede 422 no dedup, “como nas outras rotas” já citadas. O mapping do Tripadvisor já devolve 422 via `path.startsWith("/v1/curators/places/")` (`TripadvisorMappingIT` afirma `isUnprocessableEntity` no corpo vazio). A opção 3 mudaria `POST /v1/places`, que hoje espera 400, e estouraria o escopo das irmãs.

### B. Como reconhecer o path com `{id}`

Opções:

1. Prefixo `/v1/admin/places/dedup/` e sufixo `/resolve`, no mesmo método que já trata o prefixo de curadoria.
2. Incluir uma string exata na `Set` (não casa com o id no meio do path).
3. Trocar a lista por regex genérica de todas as rotas admin.

**Adotada: 1.** O id varia; a `Set` exata não serve. O prefixo + sufixo cobre `/v1/admin/places/dedup/999999999/resolve` e a URI com `/api/registration`. Regex ampla reabriria o advice inteiro e colidiria com a #88.

### C. Mapping do Tripadvisor

Opções:

1. Não mexer: o 422 já vale.
2. Acrescentar o path do mapping na lista, como a issue sugere “se aplicável”.
3. Tratar o mapping nesta issue mesmo assim, por precaução.

**Adotada: 1.** O critério “se aplicável” não se aplica: o prefixo de curadoria já cobre o PUT. Um check de regressão no IT existente basta.

### D. Auth antes da validação (#88)

Opções:

1. Fora desta issue. Só o status 400→422 no path de dedup.
2. Nesta branch, fazer o resolve devolver 401 sem JWT mesmo com corpo inválido.
3. Esperar a #88 entrar em `develop` antes de implementar a #89.

**Adotada: 1.** A #89 descreve 400 vs 422. A #88 descreve 422 vs 401 e lista curators, curator places e tripadvisor; o resolve de dedup tem o mesmo furo de ordem, mas corrigi-lo aqui duplicaria a #88 e inflaria o advice compartilhado. As duas branches reconciliam o arquivo no merge. A implementação da #89 não espera a #88.

### E. Schema

Opções:

1. Nenhuma migration.
2. Criar `V47__….sql` mesmo sem mudança de tabela.

**Adotada: 1.** O bug é só o status HTTP. V1–V46 permanecem. V47 fica reservada a quem realmente alterar o schema.

### F. Prova

Opções:

1. IT HTTP no Postgres Flyway (`DedupResolveValidationHttpPostgresTest`) + teste do controller + smoke OpenAPI. `NearbyV2AdminHttpPostgresTest#dedupResolveHttp` permanece a prova de 200/401/403/409.
2. Só `@SpringBootTest` / Mockito, sem Postgres.
3. Só inspeção manual em produção.

**Adotada: 1.** A restrição do pedido exige teste contra Postgres migrado. O IT admin de dedup já sobe esse banco. Mockito no controller não fecha o critério sozinho.

## Fora de escopo

- Implementar neste passo de plano; `/speckit.tasks`; `/speckit.implement`.
- Auth antes da validação (#88) e qualquer outra irmã #80–#99.
- Padronizar 422 em `POST /v1/places` e rotas de busca/nearby.
- Alterar regra de `MERGE` / `KEEP_SEPARATE`, jobs de dedup, mapping Tripadvisor além do check de regressão.
- Pull request, merge, comentário em issue.

## Próximo passo

`/speckit.verify` numa sessão que não implementou este código. Sem PR.
