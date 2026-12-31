# Contrato do token no login (Issue #99)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #99 (QA 31/12/2026 contra produção, `develop` @`6fcf079`) + issue fechada #72 e comentários de decisão L3/L4/L13 + decisão da rota de login em 20/12 + README/OpenAPI + código em `AuthController` linha 67.
> Branch: `fix/99-login-token-contract`. Slug: `specs/99-login-token-contract/`.
> Feedforward: Work Item `ISSUE-99`. Sessão de lean-plan `2026-12-31-issue-99-login-token-contract-lean-plan`. Parent: `ISSUE-72` (login mergeado; Work Item e sessões `2026-12-17-issue-72-login-auth` / `2026-12-20-issue-72-lean-checks`). `.graphify/GRAPH_REPORT.md` ausente. Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Overlap: a #83 (login do admin 401) e a #88 (401 vs 422 nas rotas autenticadas) tocam auth em paralelo. Este plano não implementa #83 nem #88.
> Lean-checks independentes em 31/12/2026 fecharam a prova pública `GET /v1/users/{id}`, as afirmações que faltavam em C2/C4/C5/C6 e o overlap de arquivos com a #83 e a #88.
> Marlon pediu execução autônoma: cada decisão aberta lista opções, adota a recomendação e registra em **Decisões acordadas**.

## Problem

Quem sofre: o QA de produção, o admin, os curadores e o app `voy-app-react-native` quando for ligar o login por email e senha. O QA de 31/12/2026 chamou `POST /api/registration/v1/auth/login` e viu o JWT de 1 hora no corpo, campo `token`. Não havia cabeçalho de resposta `X-User-Token`. A #99 trata isso como divergência porque a #73 escreveu “token de acesso de 1 hora no cabeçalho `X-User-Token`”.

O que a #72 realmente decidiu:

- L3 (16/12): cabeçalhos **separados**. O JWT do usuário **vai** em `X-User-Token`. `Authorization: Bearer` fica exclusivo do `API_ACCESS_TOKEN`. O filtro da API não valida JWT.
- L4 (17/12): token de **1 hora**, HMAC-SHA256, claims `userId`, `exp`, `iat`, `iss`, `aud`.
- L13 cenário 1: login válido **devolve** o token com esses claims. Cenário 5: o token emitido pelo login, **enviado** no `X-User-Token`, funciona em `POST /v1/curators/places`. Cenário 10: com `REQUIRE_API_TOKEN=true`, Bearer leva o token da API e o JWT vai no `X-User-Token`.
- Rota do login (20/12): `POST /api/registration/v1/auth/login` recebe email e senha e, quando as credenciais batem, **devolve o JWT que vai no header `X-User-Token` nas chamadas seguintes**.

A L3 nomeia o cabeçalho em que o cliente **envia** o JWT. A decisão da rota diz que o login **devolve** o JWT e que esse valor **depois** viaja em `X-User-Token`. Nenhum comentário da #72 manda colocar o JWT no cabeçalho da **resposta** do login. O contrato implementado e testado na #72 é 200 com `{ "token": "<jwt>" }` (`specs/72-login-auth/contracts/auth-login.md`, `AuthAcceptance.tokenOf`, `AuthController` linha 67). A frase curta da #73 reusa o atalho “token no `X-User-Token`” e o QA leu isso como cabeçalho de resposta.

Compatibilidade com o app: em `voy-app-react-native` (`develop`), `AxiosAdapter` devolve só `{ statusCode, body }` (`axiosResponse.data`). `HttpResponse` não expõe cabeçalhos. `RemoteSocialLogin` hoje nem lê token. O `.env.example` documenta `Authorization: Bearer <API_ACCESS_TOKEN>`. Trocar a emissão para cabeçalho de resposta quebraria o cliente HTTP atual no dia em que o login por senha entrar. Manter o corpo preserva o contrato que produção já entrega e o que o adapter consegue ler.

Verdade desejada: o login continua devolvendo o JWT de 1 hora no corpo `{ "token" }`. O cliente guarda esse valor e o envia nas chamadas seguintes no cabeçalho de **pedido** `X-User-Token`. README, OpenAPI e o handoff mobile descrevem esses dois passos sem ambiguidade. A resposta 200 do login não passa a emitir `X-User-Token`.

## Flow

1. Cliente chama `POST /api/registration/v1/auth/login` com `{ "email", "password" }`. Com `REQUIRE_API_TOKEN=true`, `ApiAccessTokenFilter` exige `Authorization: Bearer <API_ACCESS_TOKEN>` antes do login. Token de API ausente continua **401**.
2. Corpo inválido continua **422**. Credencial inválida continua **401** genérico (`error.auth.invalid.credentials`). Estouro do teto da #73 continua **429** + `Retry-After`. Nenhuma dessas respostas emite JWT.
3. Credencial válida: `LoginService` autentica, zera o contador daquele email e `AccessTokenIssuer` emite o JWT de 1 hora (`userId`, `exp`, `iat`, `iss=voy-ms-registration`, `aud=voy-app`).
4. `AuthController` responde **200** com `LoginResponse`: `{ "token": "<jwt>" }`. Sem cabeçalho de resposta `X-User-Token`. Sem JWT em `Authorization`.
5. Nas chamadas seguintes, o cliente envia `X-User-Token: <jwt>` (o filtro também aceita o prefixo `Bearer `). `JwtUserAuthenticationFilter` lê **só** esse cabeçalho de pedido, valida assinatura, `exp`, `iss` e `aud`. Token inválido não autentica; a rota protegida responde **401**. `GET /v1/users/{id}` é público e **não** prova que o filtro aceitou o JWT.
6. `Authorization: Bearer` continua exclusivo do `API_ACCESS_TOKEN`. Um JWT nesse cabeçalho não autentica o usuário.

## Impact

**Muda**

- README, OpenAPI e `docs/remote-deploy.md` passam a dizer, sem atalho: login **devolve** `{ "token" }`; o JWT **é enviado** depois em `X-User-Token`.
- OpenAPI do 200 do login descreve o corpo `LoginResponse.token` e deixa explícito que a resposta não traz `X-User-Token`.
- Testes de aceite em Postgres real travam o contrato: 200 com `token` no corpo; ausência de `X-User-Token` na resposta do login; o valor do corpo, reenviado em `X-User-Token`, autentica `POST /v1/curators/places`.
- `docs/changes/` registra a decisão de contrato (auth / HTTP).

**Não muda**

- Comportamento HTTP atual de produção: `AuthController` linha 67 continua `ResponseEntity.ok(new LoginResponse(token))`.
- Claims, TTL de 1 hora, HMAC-SHA256, bcrypt custo 12, 401/422/429, papéis lidos do banco, filtro `X-User-Token` nos pedidos.
- Schema: nenhuma migration. V1–V46 intactas. Sem `V47`.
- App mobile neste repositório. A #72 deixou ajuste do app fora, salvo issue própria. O handoff documenta o contrato que o app deve seguir.
- #83 (senha do admin vs `ADMIN_INITIAL_PASSWORD`) e #88 (ordem 401/422).
- Refresh, logout, login social.

**Overlap com irmãs #80–#99**

- #83: mesmo `POST /v1/auth/login`. Os ITs desta issue usam o admin de bootstrap de teste (`admin@voy.test` / senha de fixture), não as variáveis de produção. Não editar `AdminBootstrap`, `LoginAttemptPort` nem o reset de senha. A #83 também edita `README.md` e `docs/remote-deploy.md` para o reset; esta issue só acrescenta o contrato em dois passos e não desfaz `ADMIN_PASSWORD_RESET`. A #83 deixa `AuthController` / `LoginResponse` e o 200 do login para a #99. Depois que a #83 entrar em `develop`, mergear `develop` nesta branch antes de qualquer PR futuro.
- #88: rotas autenticadas sem `X-User-Token`. Este plano não muda filtro, `RequireUserAuthenticationFilter`, `JwtUserAuthenticationConfig` nem a ordem 401/422. A #88 edita `AuthAcceptance` / `AuthFlowBase` (hoje `invalidLoginAndSignupBodiesReturn422` espera 422 em `POST /v1/admin/curators` sem token). Esta issue pode editar esses arquivos só para travar o 200 do login (corpo `token`, ausência de `X-User-Token` na resposta) e não reabre a ordem 401/422.
- Demais #80–#82 e #84–#98: lugares, jobs, dados. Sem overlap de contrato de login.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `AuthController` / `LoginResponse` / `LoginUseCase` / `LoginService` / `AccessTokenIssuer` | **Reuso**. Emissão no corpo permanece. OpenAPI do 200 pode ganhar descrição mais clara. |
| `JwtUserAuthenticationFilter` (`HEADER = X-User-Token`) | **Reuso**. Continua lendo só o cabeçalho de pedido. |
| `ApiAccessTokenFilter` | **Reuso**. Bearer continua só o token da API. |
| `AuthAcceptance` / `LoginAuthIT` / `LoginAuthApiTokenIT` / `LoginRateLimitIT` / `AuthControllerTest` | **Editar** — afirmar corpo `token` e ausência de `X-User-Token` na resposta do login; o token do corpo autentica a curadoria. `AuthAcceptance` é compartilhado com a #88: só o contrato do 200. |
| `LoginMainConfigIT` | **Reuso** — continua lendo `token` do corpo. Não prova rota autenticada. |
| `OpenApiDocsSmokeTest` / `OpenApiConfig` | **Editar** — 200 do login com schema `LoginResponse`; descrição distingue emissão (corpo) e uso (cabeçalho de pedido). |
| `README.md` / `docs/remote-deploy.md` | **Editar** — contrato em dois passos para QA e app. |
| Flyway | **Nenhuma** migration. |
| Tipo novo de UseCase, Service, filtro ou cabeçalho de resposta | **Não criar**. |

Busca de reuso: o login, o DTO `LoginResponse`, o filtro e os ITs da #72 já existem. Não há emissão de JWT em cabeçalho de resposta no código.

## Surface

Contexto: `/api/registration`.

**`POST /v1/auth/login`** (público em relação ao JWT; API token se `REQUIRE_API_TOKEN=true`)

| Status | Quando | Corpo / cabeçalho |
| --- | --- | --- |
| 200 | Credencial válida | Corpo `{ "token": "<jwt de 1 h>" }`. Sem cabeçalho de resposta `X-User-Token`. Sem JWT em `Authorization`. |
| 401 | Email desconhecido, senha errada ou usuário sem hash; ou API token ausente | `StandardError`. Sem JWT. |
| 422 | Corpo inválido | `StandardError` de validação. Sem JWT. |
| 429 | Email ou IP bloqueado (#73) | `StandardError` + `Retry-After`. Sem JWT. |

**Chamadas autenticadas seguintes** (ex.: `POST /v1/curators/places`, `POST /v1/admin/curators`, `GET /v1/curators/places`). `GET /v1/users/{id}` continua público e não entra nesta prova.

| Cabeçalho de pedido | Valor |
| --- | --- |
| `Authorization` | `Bearer <API_ACCESS_TOKEN>` quando `REQUIRE_API_TOKEN=true` |
| `X-User-Token` | JWT lido do campo `token` do login |

OpenAPI: security scheme `userJwt` continua `apiKey` no header `X-User-Token` (pedido). O 200 do login continua `LoginResponse` com propriedade `token`. A descrição da API diz que o login devolve o JWT no corpo e que o cliente o reenvia em `X-User-Token`.

i18n: nenhuma chave nova.

README / handoff mobile: o app lê `body.token` (o `AxiosAdapter` só entrega `body`) e, nas chamadas seguintes, envia `X-User-Token`. Este plano não altera o repositório do app.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo de plano. Sem migration.

**application**

- `controller/AuthController.java` — só anotação OpenAPI do 200, se a descrição atual (“Access token”) não deixar o corpo `{ token }` explícito. A linha que devolve `LoginResponse` permanece.
- `controller/response/LoginResponse.java` — descrição OpenAPI do campo `token`: JWT de 1 hora devolvido no corpo; o cliente envia o mesmo valor no pedido `X-User-Token`.

**infrastructure**

- `config/openapi/OpenApiConfig.java` — texto da API: emissão no corpo; uso no cabeçalho de pedido `X-User-Token`; Bearer só `API_ACCESS_TOKEN`.

**docs**

- `README.md` — seção curta do contrato de login (dois passos).
- `docs/remote-deploy.md` — handoff mobile: ler `token` do corpo; enviar `X-User-Token`; Bearer continua o token da API.
- `docs/changes/2026-12-31-login-token-contract.md` — problema, decisão, impacto, validação.

**testes** (Postgres real + Flyway, `PostgresItSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos não fecham o critério de aceite)

- `AuthAcceptance` / `LoginAuthIT` — login 200: JSON `token` não vazio, claims da L4; resposta **sem** cabeçalho `X-User-Token` e **sem** JWT em `Authorization`; o valor de `token` reenviado em `X-User-Token` autentica `POST /v1/curators/places` (201 curador ativo, 403 usuário comum, 401 sem token). 401/422 do login sem campo `token` e sem `X-User-Token` na resposta.
- `LoginAuthApiTokenIT` — o mesmo contrato com `REQUIRE_API_TOKEN=true`: Bearer da API + corpo `token`; login sem Bearer continua 401 da API; pedido seguinte com os dois cabeçalhos no fluxo de curadoria.
- `LoginMainConfigIT` — continua lendo `token` do corpo. O GET `/v1/users/{id}` dessa IT **não** fecha o critério 3.
- `LoginRateLimitIT` — 429 do login sem campo `token` e sem `X-User-Token` na resposta.
- `AuthControllerTest` — 200 com `jsonPath("$.token")`; `header().doesNotExist("X-User-Token")`; resposta sem JWT em `Authorization`. 401/422/429 sem campo `token` e sem esse cabeçalho. Mockito/H2 sozinhos não fecham o aceite.
- `OpenApiDocsSmokeTest` — `/v1/auth/login` 200 referencia `LoginResponse` com propriedade `token`; scheme `userJwt` permanece header de pedido `X-User-Token`; o 200 do login **não** declara cabeçalho de resposta `X-User-Token`.
- ITs já existentes da #72/#73/#75 continuam verdes.
- `./mvnw clean verify` verde.

**fora do Landing**

- Mudar `AuthController` para emitir o JWT só no cabeçalho de resposta, ou emitir corpo e cabeçalho ao mesmo tempo.
- `AdminBootstrap`, reset de senha e demais arquivos exclusivos da #83.
- `RequireUserAuthenticationFilter`, `JwtUserAuthenticationConfig` e a ordem 401/422 da #88. `AuthAcceptance` / `AuthFlowBase` só mudam para o contrato do 200 do login.
- Repositório `voy-app-react-native`.
- Edição de V1–V46; `V47`.
- Comentário ou javadoc que explique comportamento.
- Arquivo com mais de 1000 linhas.
- Segredo em código, README ou migration.

## Criteria

1. `POST /v1/auth/login` com credencial válida responde **200** e o JSON traz `token` com JWT HMAC-SHA256, claims `userId`, `exp`, `iat`, `iss=voy-ms-registration`, `aud=voy-app` e validade de 1 hora.
2. A resposta 200 do login **não** inclui cabeçalho `X-User-Token` e **não** coloca o JWT em `Authorization`.
3. O valor de `token` do corpo, enviado no cabeçalho de **pedido** `X-User-Token`, é aceito pelo filtro numa rota que exige usuário: `POST /v1/curators/places` segue 201 para curador ativo, 403 para usuário comum e 401 sem token. `GET /v1/users/{id}` não fecha este critério.
4. Com `REQUIRE_API_TOKEN=true`, o login exige `Authorization: Bearer <API_ACCESS_TOKEN>` e continua devolvendo o JWT só no corpo `token`. O pedido seguinte usa os dois cabeçalhos.
5. 401, 422 e 429 do login não emitem JWT no corpo nem em `X-User-Token`. 401 de credencial permanece genérico.
6. OpenAPI do login declara 200 com `LoginResponse.token`. O scheme `userJwt` continua cabeçalho de pedido `X-User-Token`. O 200 do login não declara cabeçalho de resposta `X-User-Token`.
7. README e `docs/remote-deploy.md` descrevem os dois passos: ler `token` do corpo; enviar `X-User-Token` nas chamadas seguintes. Bearer permanece o token da API.
8. Nenhuma migration nova. V1–V46 intactas. Schema inalterado.
9. ITs de aceite contra Postgres real migrado pelo Flyway. `./mvnw clean verify` verde.
10. Nenhum arquivo exclusivo da #83 (`AdminBootstrap`, reset) ou da #88 (`RequireUserAuthenticationFilter`, ordem 401/422) entra neste Landing. Arquivos compartilhados (`README.md`, `docs/remote-deploy.md`, `AuthAcceptance`, `AuthFlowBase`) só mudam para o contrato do token. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.

## Decisões acordadas

Fechadas em 31/12/2026 para execução autônoma. Criteria 1–10 assumem estes valores.

### A. Onde o login entrega o JWT de 1 hora

Opções:

1. **Corpo `{ "token" }` (recomendado).** É o contrato implementado na #72, o que produção devolve hoje, o que os ITs já lêem e o que o `AxiosAdapter` do app consegue ler (`HttpResponse` só tem `body`). A L3 e a decisão de 20/12 usam `X-User-Token` como cabeçalho de **pedido** nas chamadas seguintes.
2. **Só cabeçalho de resposta `X-User-Token`, corpo vazio.** Casa com a leitura do QA na #99, mas contradiz o contrato da #72 (`auth-login.md`, `LoginResponse`) e quebra o cliente HTTP do app, que descarta cabeçalhos.
3. **Corpo e cabeçalho de resposta ao mesmo tempo.** Compatível com leitor de corpo e com QA que só olha header, mas cria duas fontes do mesmo segredo, exige `Access-Control-Expose-Headers` se houver cliente browser, e a #72 não pediu cabeçalho de resposta.

**Adotado: opção 1.** Login 200 devolve `{ "token": "<jwt>" }`. `X-User-Token` permanece o cabeçalho em que o cliente **envia** o JWT. A #99 se resolve alinhando README, OpenAPI, handoff e testes a essa decisão da #72, sem mudar o HTTP de produção.

### B. O que a implementação altera no código Java de produção

Opções:

1. **Só docs, OpenAPI e testes que travam o contrato atual (recomendado).** `AuthController` já devolve `LoginResponse`. O defeito da #99 é documentação ambígua, não a linha 67.
2. **Refatorar o controller sem mudar o JSON.** Troca cosmética, risco sem ganho de contrato.
3. **Passar a emitir também o cabeçalho de resposta.** Reabre a decisão A.

**Adotado: opção 1.** Produção continua devolvendo o corpo. Landing Java limita-se a descrições OpenAPI se o smoke exigir texto mais claro. Testes passam a afirmar a ausência de `X-User-Token` na resposta do login.

### C. App mobile nesta issue

Opções:

1. **Não alterar `voy-app-react-native` neste repositório (recomendado).** A #72 deixou o app fora, salvo issue própria. O login por email/senha ainda não está ligado no app; o adapter já lê corpo. O handoff documenta `body.token` + pedido `X-User-Token`.
2. **Abrir mudança no app nesta mesma branch.** Fora deste serviço; o pedido é o plano da #99 no backend.
3. **Mudar o backend para cabeçalho de resposta e exigir que o app passe a ler headers.** Quebra o adapter atual e a decisão A.

**Adotado: opção 1.** Compatibilidade mobile = manter o corpo que o adapter já consegue ler. Issue futura no app, quando o login por senha for implementado, segue o contrato documentado aqui.

### D. Overlap com a #83

Opções:

1. **ITs usam fixture de bootstrap de teste; não tocar `AdminBootstrap` (recomendado).** A #83 corre em paralelo na própria branch.
2. **Esperar a #83 antes de escrever o plano.** O contrato do token não depende do reset da senha do admin.
3. **Corrigir o 401 do admin neste plano.** Escopo da #83.

**Adotado: opção 1.** Qualquer PR futuro desta branch só depois de mergear `develop` quando a #83 (e a #88, se tocar o mesmo filtro) já estiver lá.

## Fora de escopo

- Implementar neste passo; `/speckit.tasks`; `/speckit.implement`.
- Emitir JWT no cabeçalho de resposta do login.
- Reset/rotação da senha do admin (#83).
- 401 antes de 422 nas rotas autenticadas (#88).
- Refresh, logout, login social, alteração do app.
- Pull request, merge, comentário em issue.

## Próximo passo

`checks.md` desta pasta alimenta a implementação e, depois, `/speckit.verify`. A implementação começa numa sessão que não escreveu este plano. Sem PR neste passo.
