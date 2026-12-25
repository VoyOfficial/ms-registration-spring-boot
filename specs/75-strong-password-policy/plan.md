# Política de senha forte (Issue #75)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #75. Spec original: GitHub #75. O `/speckit.lean-plan` não rodou antes da primeira implementação; este plano registra o critério aceito da issue para `/speckit.lean-checks`.
> Branch: `feat/75-strong-password-policy`. Slug: `specs/75-strong-password-policy/plan.md`.
> Feedforward: Work Item `ISSUE-75` existe. Parent: `ISSUE-72` (login mergeado). A #73 (limite de login e teto de signup) já está em `develop` (`1e38ec8`) e foi mergeada nesta branch em `3241a35`. O tip conferido pelos lean-checks é `17d9a66` (docs/obsidian em cima do merge).
> Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.

## Problem

Quem sofre: qualquer conta nova e o admin do bootstrap. A #72 grava a senha só como hash bcrypt (custo 12), mas `POST /v1/users`, `POST /v1/admin/curators` e `ADMIN_INITIAL_PASSWORD` aceitam valor fraco como `secret-pass`.

Verdade desejada: senha nova nesses três pontos atende a um único validador: mínimo 8 caracteres, máximo 72 bytes UTF-8, 1 maiúscula, 1 minúscula, 1 dígito e 1 caractere especial. Os dois endpoints HTTP devolvem **422** com a regra que falhou. Bootstrap com senha fraca não cria o admin e loga aviso sem o valor. Login não reaplica a regra, para hash legado continuar autenticando.

## Flow

1. Cliente chama `POST /api/registration/v1/users` com `{ "email", "password", ... }`. `@StrongPassword` em `UserRequest` usa `PasswordPolicy`. Senha fraca → **422**, `errors.password` com a mensagem i18n da primeira regra que falhou. Nenhum usuário é inserido. O 422 de validação **não** incrementa o teto de signup da #73.
2. Admin autenticado chama `POST /v1/admin/curators` com `{ "name", "email", "password" }`. `@StrongPassword` em `CreateCuratorRequest` aplica a mesma regra. Senha fraca → **422** com a regra que falhou. Nenhum curador é inserido.
3. `UserRegistryService` e `CreateCuratorService` chamam `PasswordPolicy.requireSatisfied` antes do hash, para o mesmo critério valer fora do Bean Validation.
4. Na subida, `AdminBootstrap` só avalia a política quando ainda não existe admin. `ADMIN_INITIAL_PASSWORD` fraca: não cria o admin e loga `ADMIN BOOTSTRAP - SKIPPED - ADMIN_INITIAL_PASSWORD does not meet the password policy`, sem o valor. Admin já existente com senha leftover fraca não dispara esse aviso.
5. `POST /v1/auth/login` continua aceitando a senha gravada, inclusive hash bcrypt de senha fraca legada. `LoginRequest` não leva `@StrongPassword`.

## Impact

**Muda**

- Signup e criação de curador recusam senha fraca com 422 e a regra que falhou.
- Bootstrap recusa `ADMIN_INITIAL_PASSWORD` fraca quando ainda não há admin.
- OpenAPI e README documentam a regra.
- Fixtures de teste passam a usar senha forte (`Secret1!`, `Admin1!pass`, `Curator1!`).

**Não muda**

- Hash bcrypt custo 12, 201/409/401 da #72, JWT, papéis.
- Login, 401 genérico, 422 de corpo inválido.
- Teto de login e de signup da #73, 429 e `Retry-After`.
- Schema: nenhuma migration. V1–V46 intactas.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `PasswordPolicy` | **Criar** em `domain.utils` — regra única |
| `@StrongPassword` + `StrongPasswordValidator` | **Criar** em `application.validation.strongPassword` |
| `WeakPasswordException` | **Criar** — chave i18n da regra |
| `UserRequest` / `CreateCuratorRequest` | **Editar** — `@StrongPassword` |
| `UserRegistryService` / `CreateCuratorService` | **Editar** — `requireSatisfied` antes do hash |
| `AdminBootstrap` | **Editar** — recusa senha fraca só se ainda não há admin |
| `ExceptionHandlerAdvice` | **Editar** — 422 para `WeakPasswordException` |
| `messages.properties` | **Editar** — seis chaves `error.auth.password.*` |
| `LoginRequest` / `LoginService` | **Intocado** na regra de complexidade |
| Flyway | **Nenhuma** migration nova |

## Surface

Contexto: `/api/registration`.

**`POST /v1/users`**

| Status | Quando |
| --- | --- |
| 201 | Senha atende à política. Corpo vazio. |
| 409 | Email já existe. |
| 422 | Corpo inválido, inclusive senha fraca. `errors.password` nomeia a regra. |
| 429 | Teto de signup da #73. 422 de senha fraca não conta. |

**`POST /v1/admin/curators`**

| Status | Quando |
| --- | --- |
| 201 | Admin autenticado e senha atende à política. |
| 401 / 403 | Sem token ou sem papel ADMIN. |
| 409 | Email já existe. |
| 422 | Corpo inválido, inclusive senha fraca. |

**`POST /v1/auth/login`**

Continua 200/401/422/429 da #72/#73. Não aplica a política de complexidade.

i18n:

- `error.auth.password.min.length` — `Password must be at least 8 characters`
- `error.auth.password.max.bytes` — `Password must be at most 72 bytes`
- `error.auth.password.uppercase` — `Password must contain at least 1 uppercase letter`
- `error.auth.password.lowercase` — `Password must contain at least 1 lowercase letter`
- `error.auth.password.digit` — `Password must contain at least 1 digit`
- `error.auth.password.special` — `Password must contain at least 1 special character`

OpenAPI: descrição de `info`, `UserRequest.password`, `CreateCuratorRequest.password` e 422 dos dois POSTs citam a política.

README: seção `Política de senha forte` depois da tabela de env, com a tabela de variáveis intacta, inclusive `ADMIN_INITIAL_PASSWORD`.

## Landing

**domain**

- `utils/PasswordPolicy.java`
- `exception/WeakPasswordException.java`
- `service/UserRegistryService.java`
- `service/CreateCuratorService.java`

**application**

- `validation/strongPassword/StrongPassword.java`
- `validation/strongPassword/StrongPasswordValidator.java`
- `controller/request/UserRequest.java`
- `controller/request/CreateCuratorRequest.java`
- `controller/UserController.java` — 422 OpenAPI
- `controller/AdminCuratorController.java` — 422 OpenAPI
- `advice/ExceptionHandlerAdvice.java` — 422 de `WeakPasswordException`

**infrastructure**

- `config/security/AdminBootstrap.java`
- `config/openapi/OpenApiConfig.java`
- `resources/messages.properties`

**docs**

- `README.md`
- `docs/changes/2026-12-24-strong-password-policy.md`

**testes** (ITs contra Postgres real + Flyway, `IT_DATASOURCE_*`; H2 e Mockito sozinhos não fecham a issue)

- `PasswordPolicyTest` — unidade das seis regras, 72 bytes, `requireSatisfied`
- `StrongPasswordValidatorTest` — blank fica com `@NotBlank`; senha fraca nomeia a regra
- `UserRegistryServiceTest` / `CreateCuratorServiceTest` — senha fraca não persiste
- `UserControllerTest` / `AdminCuratorControllerTest` — 422 com a regra
- `LoginAuthIT` / `LoginAuthApiTokenIT` — 422 HTTP no Postgres; login legado com senha fraca; nenhum insert
- `AdminBootstrapWeakPasswordIT` — não cria admin; aviso sem o valor
- `AdminBootstrapExistingAdminWeakPasswordIT` — admin existente não dispara o aviso
- `AdminBootstrapIT` — senha forte ainda cria o admin
- `SignupRateLimitIT#weakPassword422DoesNotConsumeSignupCap` — 422 de senha fraca não gasta o teto
- `OpenApiDocsSmokeTest` — política no OpenAPI
- `./mvnw clean verify` verde

**fora do Landing**

- Rate limit da #73, CAPTCHA, abertura extra de cadastro
- Reaplicar a regra no login
- Migration Flyway
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Edição de V1–V46

## Criteria

1. A regra única exige mínimo 8 caracteres, máximo 72 bytes UTF-8, 1 maiúscula, 1 minúscula, 1 dígito e 1 caractere especial. Cada falha aponta a própria chave i18n.
2. `POST /v1/users` com senha fraca responde **422**, informa a regra que falhou e não insere o usuário.
3. `POST /v1/admin/curators` com senha fraca responde **422**, informa a regra que falhou e não insere o curador.
4. `ADMIN_INITIAL_PASSWORD` fraca, sem admin ainda, não cria o admin e loga aviso sem o valor da senha. Admin já existente não dispara esse aviso.
5. HTTP, serviços e bootstrap usam o mesmo `PasswordPolicy`. `LoginRequest` não aplica a regra.
6. `POST /v1/auth/login` autentica hash bcrypt de senha fraca já gravada.
7. Unidade da regra e ITs contra Postgres migrado pelo Flyway cobrem signup, curador, bootstrap e login legado. Mockito ou H2 sozinhos não fecham o critério.
8. README e OpenAPI documentam a regra. A tabela de variáveis do README permanece contínua, inclusive `ADMIN_INITIAL_PASSWORD`.
9. Depois do merge da #73, 422 de senha fraca em `POST /v1/users` não incrementa o teto de signup por IP.
10. Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration.
11. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
12. `./mvnw clean verify` verde com `IT_DATASOURCE_*`.

## Fora de escopo

- Rate limit (#73), CAPTCHA, refresh, logout.
- Troca de senha, reset, histórico.
- Reaplicar a política no login ou invalidar hash legado.
- Pull request, merge, comentário em issue.

## Próximo passo

`/speckit.lean-checks` deriva `specs/75-strong-password-policy/checks.md` e confere o Landing já presente nesta branch, depois do merge de `develop` com a #73.
