# Autenticar antes de validar o corpo (Issue #88)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #88 (QA 31/12/2026 contra produção no Render, `develop` @ `6fcf079`) + decisões L3/L4/L6/L9/L13 da #72 + L10/#73 (API token e JWT em cabeçalhos separados) + #75 (422 de senha fraca só depois do login).
> Branch: `fix/88-auth-before-validation`. Slug: `specs/88-auth-before-validation/plan.md`.
> Feedforward: Work Item `ISSUE-88` existe em `docs/obsidian/Work Items/Bugs/ISSUE-88.md`. Sessão de lean-plan: `docs/obsidian/Sessions/2026-12-31-issue-88-lean-plan.md`. Parent: nenhum (`has_parent` falso). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`. Grafo `.graphify/GRAPH_REPORT.md` ausente.
> Irmãs #80–#99 correm em paralelo. A #89 (dedup 400 vs 422) edita `ExceptionHandlerAdvice.UNPROCESSABLE_VALIDATION_PATHS`. Este plano **não** edita esse arquivo. Schema: última migration `V46`; esta issue **não** cria `V47`.

## Problem

Quem sofre: o admin e os curadores, e qualquer cliente que chame as rotas protegidas. Hoje `JwtUserAuthenticationFilter` só preenche o `SecurityContext` quando o `X-User-Token` é um JWT válido. Token ausente, em branco, malformado, expirado ou com `iss`/`aud` errado segue adiante sem autenticar e **sem** responder 401. O 401 atual nasce no serviço (`UnauthenticatedException`) **depois** do `@RequestBody @Valid`. Por isso, sem login e com corpo inválido (por exemplo `{}`):

- `POST /api/registration/v1/admin/curators` → **422**
- `POST /api/registration/v1/curators/places` → **422**
- `PUT /api/registration/v1/curators/places/{id}/tripadvisor-mapping` → **422**

Com corpo válido e sem login, as mesmas rotas já devolvem **401**. O token da API (`Authorization: Bearer`) continua obrigatório quando `REQUIRE_API_TOKEN=true`; a rota não fica aberta. A falha é de ordem: a validação do corpo revela o contrato a quem ainda não se autenticou. A L9 da #72 já pede 401 sem token ou com token inválido, e 403 só com token válido sem o papel.

A mesma ordem aparece em `POST /v1/admin/places/dedup/{id}/resolve` (hoje **400** de validação sem login, porque o path não está em `UNPROCESSABLE_VALIDATION_PATHS`) e em `GET /v1/curators/places` (já 401, sem corpo). `AuthAcceptance.invalidLoginAndSignupBodiesReturn422` afirma **422** em `POST /v1/admin/curators` com `{"name":"A"}` **sem** `X-User-Token` — o bug está gravado na suíte.

Verdade desejada: nas rotas que já exigem usuário autenticado, falta ou invalidez do JWT devolve **401** `error.auth.unauthenticated` **antes** da leitura e da validação do corpo. Com JWT válido, o 422 (ou o 400 do dedup, até a #89) permanece. Login e signup públicos continuam 422 sem `X-User-Token`. O papel continua lido do banco no serviço, depois da validação.

## Flow

1. Cliente chama uma rota protegida sob `/api/registration`. Com `REQUIRE_API_TOKEN=true`, `ApiAccessTokenFilter` (ordem `HIGHEST_PRECEDENCE + 20`) exige `Authorization: Bearer <API_ACCESS_TOKEN>`. Token de API ausente ou errado continua **401** `error.security.api.access.unauthorized`, sem olhar o JWT do usuário e sem validar o corpo.
2. `JwtUserAuthenticationFilter` (ordem `+ 30`) lê `X-User-Token`, valida HMAC-SHA256, `exp`, `iss` e `aud`, e só então grava `userId` no `SecurityContext`. Token ruim continua **sem** autenticar; o filtro **não** passa a rejeitar rotas públicas (nearby, search, recommendations usam o usuário só quando o token existe).
3. Filtro novo `RequireUserAuthenticationFilter` (ordem `+ 40`), só nos paths da decisão B, casa o path **dentro** do context-path `/api/registration` (mesmo `ServletRequestPathUtils` de `ApiAccessTokenFilter`, inclusive path percent-encoded). Padrões: `POST /v1/admin/curators`, `POST|GET /v1/curators/places`, `PUT /v1/curators/places/*/tripadvisor-mapping`, `POST /v1/admin/places/dedup/*/resolve`. Sem `userId` autenticado (`CurrentUserPort.getCurrentUserId()` nulo: header ausente, em branco, JWT ruim): escreve **401** `StandardError` com `error.auth.unauthenticated` (`Missing or invalid user token`) e **encerra**. Não chama a cadeia. Bean Validation, parse JSON e o controller não rodam. O 401 usa `MessageSource`, `errors` vazio, `path` = `request.getRequestURI()`, sem `WWW-Authenticate`.
4. Com `userId` presente, a cadeia segue. `@Valid` no `@RequestBody` devolve o status de validação atual da rota (422 nas três rotas da issue; 400 no dedup até a #89). Corpo válido entra no use case.
5. O serviço lê o papel no banco (L6): admin em criar curador e no dedup; CURATOR + linha ativa em `registration.curator` na curadoria e no mapping. Sem papel → **403**. Sem `userId` no serviço continua `UnauthenticatedException` (rede de segurança se o filtro não cobrir um caller interno).
6. Rotas públicas (`POST /v1/auth/login`, `POST /v1/users`, `GET /v1/users/{id}`, places) **não** entram no filtro novo. Login e signup com corpo inválido seguem **422**.

Erro e status:

| Condição | Status |
| --- | --- |
| API token ausente/errado (`REQUIRE_API_TOKEN=true`) | 401 do filtro da API |
| Rota protegida, JWT ausente/inválido, corpo qualquer | **401** `error.auth.unauthenticated` |
| Rota protegida, JWT válido, corpo inválido | 422 (dedup: 400 até a #89) |
| Rota protegida, JWT válido, papel insuficiente, corpo válido | 403 |
| Login/signup, corpo inválido, sem JWT | 422 |

## Impact

**Muda**

- Sem login, as rotas protegidas com corpo inválido passam de 422 (ou 400 no dedup) para **401**.
- Token de usuário expirado, assinatura inválida, sem `exp`, `iss`/`aud` errado ou malformado, com corpo inválido, também passa a **401** nessas rotas.
- Testes `@SpringBootTest` que hoje chamam essas rotas **sem** `X-User-Token` e esperam 201/200/403/422 passam a receber 401; precisam enviar um JWT de teste ou passar a afirmar 401.
- `AuthAcceptance.invalidLoginAndSignupBodiesReturn422` deixa de esperar 422 em `POST /v1/admin/curators` sem token.

**Não muda**

- 200/201/409/403 com JWT válido e papel certo ou errado, corpo válido.
- 422 de senha fraca (#75) **depois** do login de admin.
- 401 genérico do login, 429 da #73, bcrypt, JWT de 1 h, cabeçalhos separados (L3).
- `JwtUserAuthenticationFilter` continua opcional nas rotas públicas.
- `ExceptionHandlerAdvice` e `UNPROCESSABLE_VALIDATION_PATHS` (overlap com a #89: esta issue não padroniza 400 vs 422).
- Schema: nenhuma migration. V1–V46 intactas. Sem `V47`.
- Contrato do login (#99), política de senha, rate limit, nearby/search/discover.

**Overlap com a #89**

- A #89 inclui o path do dedup (e talvez o mapping) na lista de 422. Esta issue só antecipa o 401. Depois das duas, dedup sem login → 401; dedup com admin e `{}` → 422. Quem mergear por último rebaseia `develop` e não reabre o 400/422 aqui.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `JwtUserAuthenticationFilter` | **Reuso** — continua só autenticando; não vira gate global |
| `ApiAccessTokenFilter` | **Reuso de padrão** — `OncePerRequestFilter`, `StandardError`, `pathWithinApplication`, ordem de filtro |
| `CurrentUserPort` | **Reuso** — o gate lê o mesmo `userId` do `SecurityContext`. O filtro em `infrastructure` depende da porta de `domain`, não de `CurrentUserHelper` (`application`) |
| `UnauthenticatedException` + handler 401 | **Reuso** — chave `error.auth.unauthenticated`; o filtro escreve o mesmo contrato |
| `CreateCuratorService`, `CurationService`, `ListCuratedPlacesService`, `TripadvisorMappingService`, `PlaceDedupResolveService` | **Intocados** — 401/403 de papel permanecem |
| `AdminCuratorController`, `CuratorPlaceController`, `PlaceDedupAdminController` | **Intocados** — `@Valid` permanece |
| `ExceptionHandlerAdvice` | **Intocado** — #89 |
| `RequireUserAuthenticationFilter` | **Criar** em `infrastructure.config.security` |
| Registro do filtro | **Editar** `JwtUserAuthenticationConfig` (ordem `+ 40`) |
| Flyway | **Nenhuma** migration |

Busca de reuso: não há interceptor MVC nem segundo filtro de usuário. O 401 de usuário hoje só existe via `UnauthenticatedException` no advice. Não criar `HandlerInterceptor` (rodaria depois do mapeamento e exigiria registro MVC extra). Não mover a checagem para cada controller.

## Surface

Contexto: `/api/registration`. JWT em `X-User-Token`. API token em `Authorization: Bearer` quando `REQUIRE_API_TOKEN=true`.

**Rotas do gate (decisão B)**

| Método | Path | Sem JWT, corpo `{}` | JWT válido, corpo inválido | JWT válido, corpo válido |
| --- | --- | --- | --- | --- |
| POST | `/v1/admin/curators` | **401** | 422 | 201 admin / 403 outro papel |
| POST | `/v1/curators/places` | **401** | 422 | 201 curador ativo / 403 |
| PUT | `/v1/curators/places/{id}/tripadvisor-mapping` | **401** | 422 | 200 curador ativo / 403 |
| GET | `/v1/curators/places` | **401** (já era) | n/a | 200 / 403 |
| POST | `/v1/admin/places/dedup/{id}/resolve` | **401** | 400 até a #89 | 200 admin / 403 |

Corpo do 401 novo: o mesmo `StandardError` do `UnauthenticatedException` atual (`status` 401, `error` `Unauthorized`, `message` `Missing or invalid user token`, `path` da request, `errors` vazio). Sem detalhe de validação. Sem `WWW-Authenticate`. Sem email, senha ou token no corpo.

**Rotas fora do gate**

| Método | Path | Corpo inválido sem JWT |
| --- | --- | --- |
| POST | `/v1/auth/login` | 422 |
| POST | `/v1/users` | 422 |
| GET | `/v1/users/{id}` | n/a (não exige JWT) |
| Places nearby/search/discover/recommendations/details/sponsored | como hoje |

i18n: nenhuma chave nova. Reusa `error.auth.unauthenticated`.

OpenAPI: as rotas protegidas já declaram 401. `OpenApiDocsSmokeTest` permanece. Não documentar 422 “antes” do 401.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**infrastructure**

- `config/security/RequireUserAuthenticationFilter.java` — **criar**. Gate só nos padrões da decisão B. 401 + `StandardError` + `MessageSource`. Casa path com `ServletRequestPathUtils.pathWithinApplication()`. Lê `userId` via `CurrentUserPort`.
- `config/security/JwtUserAuthenticationConfig.java` — **editar**. Registrar o filtro novo na ordem `Ordered.HIGHEST_PRECEDENCE + 40`, URL `/*`, depois do JWT.

**application / domain**

- Nenhum controller, request, use case ou advice.

**docs** (na implementação, não neste plano)

- `docs/changes/2026-12-31-auth-before-validation.md` — segurança e contrato HTTP (`.cursor/rules/documentation.mdc`).

**testes** (Postgres real + Flyway, `PostgresItSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham os critérios)

- `AuthBeforeValidationIT` — **criar**. `@SpringBootTest` + `PostgresItSupport` (Postgres real, Flyway até V46, `ddl-auto=none`). Perfil com `voy.security.require-api-token=true` e token de API de teste, como o QA da issue. Sem `X-User-Token`, com `Authorization: Bearer` da API, corpo `{}`: 401 nas três rotas da issue, no GET da lista e no dedup (`unauthenticatedInvalidBodiesReturn401`, `listAndDedupWithoutJwtReturn401`). Corpo do 401 igual ao 401 com corpo válido e sem login (canonical, sem `timestamp`) (`unauthenticated401BodyMatchesValidPayload401`). JWT expirado, assinatura inválida, sem `exp`, `iss` errado, `aud` errado, malformado ou header em branco + `{}` → 401 (`invalidJwtWithInvalidBodyReturns401`). JWT válido de admin + `{}` em criar curador → 422. JWT válido de curador + `{}` em curadoria e mapping → 422. JWT válido de admin + `{}` no dedup → 400 (contrato atual; a #89 pode mudar para 422 depois) (`authenticatedInvalidBodiesKeepValidationStatus`). Login e signup `{}` sem JWT → 422 (`publicLoginAndSignupInvalidBodiesStay422`). API token ausente + `{}` numa rota protegida → 401 da API (`Missing or invalid API access token`), não o 401 de usuário (`missingApiTokenBeatsUserAuthAndValidation`). Papel insuficiente + `{}` continua 422/400; papel insuficiente + corpo válido continua 403 (`wrongRoleInvalidBodyKeepsValidationStatus`). Nearby/search/recommendations sem `X-User-Token` não viram 401 (`publicPlaceReadsStayOpenWithoutUserJwt`).
- `AuthAcceptance` e `AuthFlowBase` — **editar**. A linha que espera 422 em `POST /v1/admin/curators` sem token passa a esperar 401. Acrescentar `unauthenticatedInvalidProtectedBodiesReturn401`: as três rotas da issue com `{}` sem login → 401, com `@Test` em `AuthFlowBase` para `LoginAuthIT` e `LoginAuthApiTokenIT`.
- `AdminCuratorControllerTest`, `CuratorPlaceControllerTest`, `PlaceDedupAdminControllerTest` — **editar**. Chamadas que esperam 201/200/403/422 enviam `X-User-Token` de teste (o segredo já está em `src/test/resources/application.yaml`). Chamada sem token, inclusive com corpo inválido, espera 401. `missingTokenReturns401` continua 401.
- `CuratorPlaceJwtAuthenticationTest`, `TripadvisorMappingIT`, `NearbyV2AdminHttpPostgresTest` — já mandam JWT nos fluxos felizes; o caso sem token já espera 401. Ajustar só se algum 422/403 estiver sem token.
- `RequireUserAuthenticationFilterTest` — unidade do matcher de path (context-path, path percent-encoded, paths públicos ignorados, path protegido sem autenticação escreve 401). Não substitui o IT.
- `LoginAuthIT`, `LoginAuthApiTokenIT`, `LoginMainConfigIT` continuam verdes.
- `ArchitectureFitnessTest` continua verde.
- `./mvnw clean verify` verde com `IT_DATASOURCE_*`.

**fora do Landing**

- `ExceptionHandlerAdvice`, `UNPROCESSABLE_VALIDATION_PATHS`, qualquer mudança 400→422 (#89)
- `JwtUserAuthenticationFilter` como gate global
- Checagem de papel ADMIN/CURATOR no filtro
- Spring Security servlet chain (`spring-boot-starter-security`)
- Migration Flyway, `V47`, edição de V1–V46
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Issues #80–#87 e #90–#99, salvo o rebase se a #89 entrar antes

## Criteria

1. Sem `X-User-Token`, com corpo `{}`, `POST /v1/admin/curators`, `POST /v1/curators/places` e `PUT /v1/curators/places/{id}/tripadvisor-mapping` respondem **401**, não 422. Com `REQUIRE_API_TOKEN=true`, o `Authorization: Bearer` da API vai junto.
2. O mesmo 401 vale para JWT expirado, assinatura inválida, sem `exp`, `iss`/`aud` errado, valor malformado ou `X-User-Token` em branco, mesmo com corpo inválido.
3. O 401 sem login e corpo inválido tem status, `message` `Missing or invalid user token` e corpo canônico iguais ao 401 sem login e corpo válido. Sem mapa `errors` de validação.
4. `GET /v1/curators/places` e `POST /v1/admin/places/dedup/{id}/resolve` sem JWT também respondem **401** antes da validação (dedup com `{}` deixa de ser 400 nesse caso).
5. Com JWT válido, corpo inválido continua **422** em `POST /v1/admin/curators`, `POST /v1/curators/places` e `PUT /v1/curators/places/{id}/tripadvisor-mapping`. Dedup com admin e `{}` continua **400** nesta issue.
6. Com JWT válido e corpo válido, 201/200/403/409 seguem a #72 (admin cria curador; curador ativo cura; usuário comum e curador inativo recebem 403). Mapping com curador ativo e corpo válido continua **200**.
7. `POST /v1/auth/login` e `POST /v1/users` com corpo inválido e sem `X-User-Token` continuam **422**.
8. Com `REQUIRE_API_TOKEN=true`, API token ausente numa rota protegida continua **401** da API, mesmo com corpo inválido, e a mensagem permanece `Missing or invalid API access token`.
9. Papel insuficiente com JWT válido e corpo **inválido** continua o status de validação (422/400), não 403. Papel insuficiente com corpo válido continua **403**.
10. `JwtUserAuthenticationFilter` segue opcional nas rotas públicas. Nearby/search/recommendations sem `X-User-Token` não passam a 401.
11. ITs desta issue (`AuthBeforeValidationIT`) rodam contra Postgres real migrado pelo Flyway (V46) via `PostgresItSupport`. Mockito ou H2 sozinhos não fecham o critério. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.
12. Nenhuma migration V1–V46 é editada. Esta issue não adiciona `V47`. `ExceptionHandlerAdvice` não é editado.
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
14. Testes `@SpringBootTest` das rotas protegidas que exercitam 201/200/403/422 enviam JWT. `LoginAuthIT`, `LoginAuthApiTokenIT` e `LoginMainConfigIT` continuam verdes.

## Decisões acordadas

Marlon pediu execução autônoma. Cada item lista opções, a recomendação adotada e o motivo. Criteria 1–14 assumem estes valores.

### A. Onde barrar o anônimo

1. Filtro servlet novo, depois do JWT, só nos paths protegidos, 401 antes do `DispatcherServlet`.
2. `HandlerInterceptor.preHandle` lançando `UnauthenticatedException`.
3. Tirar `@Valid` e checar o usuário no controller antes de validar.

**Adotada: 1.** O filtro corre antes do parse e do `@Valid`, no mesmo estilo de `ApiAccessTokenFilter`. Interceptor depende de registro MVC e da ordem do handler. Tirar `@Valid` quebra a convenção de Bean Validation no `Request`.

### B. Quais rotas entram no gate

1. Só as três rotas da issue #88.
2. Todas as rotas que hoje lançam `UnauthenticatedException`: as três, `GET /v1/curators/places` e `POST /v1/admin/places/dedup/{id}/resolve`.
3. Prefixos `/v1/admin/**` e `/v1/curators/**`.

**Adotada: 2.** O GET já é 401. O dedup tem o mesmo furo (hoje 400 sem login). Prefixo pegaria rota futura que ainda não exige JWT. A #89 continua dona do 400 vs 422 no dedup autenticado.

### C. O que conta como não autenticado

1. Qualquer request sem `userId` no `SecurityContext` (header ausente, JWT ruim, expirado, `iss`/`aud` errado).
2. Só header ausente; JWT ruim segue para a validação e só então 401 se o corpo for válido.
3. Header ausente → 401; JWT ruim → 401 só depois da validação.

**Adotada: 1.** A L9 já trata token inválido como 401. O filtro JWT já falha fechado ao não autenticar. Um único predicado (`CurrentUserPort` / `userId` nulo) cobre ausência e invalidez.

### D. 403 antes da validação

1. Só autenticação (JWT válido) antes do corpo; papel e `curator.active` ficam no serviço, depois do `@Valid`.
2. Também exigir ADMIN/CURATOR no filtro, para papel errado + corpo inválido virar 403.
3. Consultar papel no filtro.

**Adotada: 1.** A issue pede 401. O papel é lido do banco a cada chamada (L6). Colocar JDBC no filtro mistura camadas. Usuário autenticado com corpo inválido continua 422; 403 só com corpo válido, como hoje.

### E. Corpo do 401

1. O mesmo `StandardError` e a mesma chave `error.auth.unauthenticated` do advice atual.
2. O corpo do `ApiAccessTokenFilter` (`Missing or invalid API access token`).
3. 401 sem corpo.

**Adotada: 1.** Cliente que hoje recebe 401 com corpo válido e sem login continua vendo a mesma mensagem. O 401 da API permanece distinto (critério 8).

### F. `UnauthenticatedException` no serviço

1. Manter como rede de segurança.
2. Remover dos serviços e confiar só no filtro.
3. Mover também o 403 para o filtro.

**Adotada: 1.** Mudança mínima. O filtro é o gate HTTP; o serviço ainda recusa `userId` nulo.

### G. `ExceptionHandlerAdvice` e a #89

1. Não editar o advice nesta issue.
2. Aproveitar e incluir o path do dedup na lista de 422.
3. Trocar o gate para o advice escolher 401 quando não houver usuário.

**Adotada: 1.** A #89 já altera `UNPROCESSABLE_VALIDATION_PATHS`. O filtro responde 401 sem passar pelo advice. Overlap de arquivo fica zero.

### H. Migration

1. Nenhuma. Sem `V47`.
2. `V47` só se o gate precisasse de tabela.
3. Editar migration aplicada.

**Adotada: 1.** A ordem HTTP não persiste nada. V1–V46 intactas.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`; `/speckit.lean-checks` como implementação.
- Padronizar 400 vs 422 (#89).
- Contrato do login no corpo vs header (#99).
- Reset da senha do admin (#83).
- Pull request, merge, comentário em issue.

## Próximo passo

Implementar o Landing numa sessão nova. Depois, `/speckit.verify` numa sessão que não escreveu o código. Sem pull request neste passo.
