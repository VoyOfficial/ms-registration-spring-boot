# Limitar tentativas de login (Issue #73)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #73 + decisões A–G acordadas em 24/12/2026 (comentários na issue) + decisões L9/L10/L12/L13/L14 da #72 + login já em `develop` (`POST /v1/auth/login`).
> Branch: `plan/73-login-rate-limit`. Slug: `specs/73-login-rate-limit/plan.md`.
> Feedforward: Work Item `ISSUE-73` e sessão `2026-12-24-issue-73-login-rate-limit-lean-plan` existem. Parent: `ISSUE-72` (login mergeado). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> A #75 (senha forte, `feat/75-strong-password-policy`) corre em paralelo e também toca `POST /v1/users`, `UserController`, `UserRegistryService`, `ExceptionHandlerAdvice`, `messages.properties` e `OpenApiDocsSmokeTest`. Este plano **não** implementa a #75. **Antes de qualquer PR da #73, `develop` precisa ser mergeado nesta branch depois que a #75 entrar em `develop`.**

## Problem

Quem sofre: o admin, os curadores e, depois da abertura do signup, qualquer usuário comum. Hoje `POST /api/registration/v1/auth/login` aceita tentativas ilimitadas de email + senha. A resposta 401 é genérica (L9), mas um atacante ainda pode testar senhas em série, inclusive contra emails que não existem. A #72 adiou o limite de propósito (L10) porque no lançamento só o admin e os 4 curadores entram; a #73 precisa estar no ar **antes** de abrir o cadastro público (L14).

Verdade desejada: depois de 5 falhas por email ou 20 por IP numa janela de 15 minutos, o login responde **429** com `Retry-After` e lockout de 15 minutos, com o mesmo corpo para email existente e inexistente. Abaixo do teto o 401 genérico permanece. Um login bem-sucedido zera só o contador daquele email. Os limites ficam em `voy.security.login-rate-limit.*`. Os contadores e lockouts vivem no Postgres e sobrevivem a restart e a spin-down do plano free do Render. O signup público `POST /v1/users` ganha um teto próprio, só por IP.

## Flow

1. Cliente chama `POST /api/registration/v1/auth/login` com `{ "email", "password" }`. Com `REQUIRE_API_TOKEN=true`, o `ApiAccessTokenFilter` exige `Authorization: Bearer` **antes** de qualquer limite. Token de API ausente continua **401**, sem incrementar contador.
2. Corpo inválido (email/senha ausentes ou email malformado) continua **422**. Não conta como falha de login.
3. `AuthController` resolve o IP do cliente com a decisão D (`CF-Connecting-IP` quando presente e não vazio; senão `request.getRemoteAddr()`; nunca o leftmost de `X-Forwarded-For`) e chama `LoginUseCase.login(email, password, clientIp)`.
4. `LoginService`:
   - Normaliza o email com `EmailNormalizer` (já usado no login).
   - Consulta `LoginAttemptPort`: se o email **ou** o IP estiver bloqueado, lança `TooManyLoginAttemptsException` com os segundos restantes. **Não** consulta o usuário e **não** roda bcrypt (decisão F).
   - Segue o fluxo atual: busca por email, bcrypt dummy se o usuário não existe ou não tem hash, `InvalidCredentialsException` genérica se a senha não bate.
   - Falha de credencial: incrementa o contador do email normalizado **e** o do IP, na mesma janela, cada um com um único `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING` (decisão G). Se algum dos dois atingir o teto, o lockout de 15 minutos começa agora.
   - Sucesso: zera o contador **daquele email**. O contador do IP **não** zera (decisão E). Emite o JWT de 1 h como hoje.
5. `ExceptionHandlerAdvice` mapeia `TooManyLoginAttemptsException` para **429**, corpo `StandardError` com chave `error.auth.too.many.attempts`, cabeçalho `Retry-After` em segundos (inteiro ≥ 1). O corpo é idêntico para email existente e inexistente. Sem email, sem senha, sem dizer qual teto (email ou IP) disparou.
6. Enquanto o bloqueio vale, até a senha correta recebe **429**. Depois do lockout, o próximo login válido volta a **200**.
7. Signup `POST /v1/users`: o mesmo resolvedor de IP; teto **só por IP**, contador separado do login. Checa o lockout **antes** de criar o usuário. Tentativa que chega a 201 ou 409 incrementa o contador de signup daquele IP. 422 de validação **não** incrementa. Estouro → **429** + `Retry-After`, chave `error.auth.signup.too.many.attempts`. Não reutiliza o contador de falha de login. Um login bloqueado não impede cadastro, e um IP bloqueado no signup não impede login.

Janela e lockout: falhas (login) ou tentativas (signup) contam dentro da janela corrente de 15 minutos. Ao atingir o teto, `locked_until` fica agora + 15 minutos. Passado `locked_until`, o próximo pedido válido segue o fluxo normal e a janela recomeça.

## Impact

**Muda**

- Login passa a recusar rajadas de senha errada por email e por IP.
- Contrato do login ganha **429** + `Retry-After`.
- `LoginUseCase` passa a receber o IP já resolvido (o domínio não lê cabeçalho HTTP).
- `POST /v1/users` ganha teto próprio por IP e **429**.
- Tabela nova de tentativas (Flyway **V46+**; V1–V45 intactas).
- OpenAPI do login e do signup documenta 429.

**Não muda**

- 200 com `{ "token" }`, 401 genérico, 422 de corpo inválido, JWT em `X-User-Token`, papéis lidos do banco, bcrypt custo 12, dummy hash quando o email não existe.
- `POST /v1/admin/curators`, rotas de curadoria, nearby/search/discover.
- Política de senha da #75: nenhum arquivo de validação de senha, README de complexidade ou bootstrap `ADMIN_INITIAL_PASSWORD` entra neste trabalho.
- App mobile. Refresh, logout, CAPTCHA, lista de IPs bloqueados na mão.

**Ordem de integração**

- Implementar e revisar a #73 nesta branch.
- Não abrir PR da #73 enquanto a #75 não estiver em `develop`.
- Depois que a #75 entrar em `develop`, mergear `develop` nesta branch, resolver o overlap de `POST /v1/users` e só então abrir PR.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `LoginService` / `LoginUseCase` / `LoginRequest` / `AuthController` | **Editar** — IP no use case; checagem e incremento no service |
| `EmailNormalizer` | **Reuso** — chave do contador por email |
| `InvalidCredentialsException` + 401 genérico | **Reuso** — falha abaixo do teto continua 401 |
| `PasswordHasher` + dummy hash | **Reuso** — bloqueio ocorre **antes** do bcrypt |
| `ApiAccessTokenFilter` | **Reuso** — 401 de API token não conta tentativa |
| `ExceptionHandlerAdvice` / `StandardError` / `messages.properties` | **Editar** — handler 429 + `Retry-After` |
| `DestinationQuotaPort` + `JdbcDestinationQuotaAdapter` | **Reuso de padrão** — upsert atômico em JDBC, sem copiar a porta de quota |
| `UserRegistryUseCase` / `UserRegistryService` / `UserController` | **Editar** — IP no cadastro; teto só por IP |
| `LoginAttemptPort` | **Criar** (domínio) |
| `JdbcLoginAttemptAdapter` | **Criar** (infrastructure, JDBC como a quota) |
| `TooManyLoginAttemptsException` | **Criar** |
| `TooManySignupAttemptsException` | **Criar** (ou a mesma família, com chave i18n própria) |
| `ClientIpResolver` | **Criar** na camada `application`; o domínio só recebe `String` |
| `LoginRateLimitProperties` | **Criar** em `infrastructure.config`, prefixo `voy.security.login-rate-limit` |
| `SignupRateLimitProperties` | **Criar** em `infrastructure.config`, prefixo `voy.security.signup-rate-limit` |
| Flyway | **Criar** `V46__login_attempt.sql` (ou o próximo livre se outra migration entrar em `develop` antes) |
| Redis / Key Value / Bucket4j / filtro servlet genérico | **Não criar** nesta entrega |

Busca de reuso: não há `RateLimit`, `Retry-After` nem leitura de `CF-Connecting-IP` / `X-Forwarded-For` no código. O 429 que existe hoje é só `OverQueryLimitApiClientException` (Google) e **não** serve de contrato para login.

## Surface

Contexto: `/api/registration`.

**`POST /v1/auth/login`** (público em relação ao JWT; API token se `REQUIRE_API_TOKEN=true`)

| Status | Quando | Corpo / cabeçalho |
| --- | --- | --- |
| 200 | Credencial válida e nenhum bloqueio ativo | `{ "token": "<jwt>" }` |
| 401 | Email desconhecido, senha errada ou usuário sem hash, **abaixo** do teto | `StandardError`, `error.auth.invalid.credentials`. Idêntico nos três casos. |
| 422 | Corpo inválido | `StandardError` de validação. Não incrementa contador. |
| 429 | Email ou IP bloqueado | `StandardError`, `error.auth.too.many.attempts`. `Retry-After: <segundos>`. Mesmo corpo se o email existe ou não. Sem `WWW-Authenticate`. |

**`POST /v1/users`**

| Status | Quando |
| --- | --- |
| 201 / 409 / 422 | Como hoje. 201 e 409 incrementam o contador de signup do IP. 422 não incrementa. |
| 429 | IP acima do teto de cadastro. `Retry-After`. Chave `error.auth.signup.too.many.attempts`. O 409 de email já existente **continua** 409 abaixo do teto (enumeração residual; o limite reduz o volume). |

i18n novo:

- `error.auth.too.many.attempts` — mensagem genérica, sem email e sem “conta bloqueada”.
- `error.auth.signup.too.many.attempts` — signup.

Propriedades (defaults da decisão A no login; signup com default de plano 10, porque a decisão C não fixou o número; todas configuráveis):

```yaml
voy:
  security:
    login-rate-limit:
      enabled: true
      email-max-failures: 5
      ip-max-failures: 20
      window: 15m
      lockout: 15m
    signup-rate-limit:
      enabled: true
      ip-max-attempts: 10
      window: 15m
      lockout: 15m
```

Env correspondentes (`VOY_LOGIN_RATE_LIMIT_*`, `VOY_SIGNUP_RATE_LIMIT_*`) só se o time quiser override no Render; o yaml já lê `${...:default}` no padrão do serviço. Sem segredo novo. Sem propriedade de modo de IP: a regra D vale em todo ambiente.

OpenAPI: `AuthController` e `UserController` declaram 429 + cabeçalho `Retry-After`. `OpenApiDocsSmokeTest` passa a exigir `responses.429` no login e no signup.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `usecase/LoginUseCase.java` — `login(String email, String password, String clientIp)`
- `service/LoginService.java` — guarda antes do lookup/bcrypt, incremento, reset só do email
- `ports/LoginAttemptPort.java` — bloqueio, incremento atômico, reset de email, `retryAfterSeconds` (assinatura fecha na implementação; o porto não conhece HTTP)
- `exception/TooManyLoginAttemptsException.java` — carrega `retryAfterSeconds`, chave i18n
- `exception/TooManySignupAttemptsException.java` — chave i18n própria
- `usecase/UserRegistryUseCase.java` + `service/UserRegistryService.java` — IP no cadastro; teto só por IP

**application**

- `controller/AuthController.java` — resolve IP, passa ao use case; OpenAPI 429
- `controller/UserController.java` — resolve IP, passa ao use case; OpenAPI 429
- `advice/ExceptionHandlerAdvice.java` — 429 + `Retry-After` (hoje 712 linhas; o handler novo cabe no teto de 1000)
- `ClientIpResolver` (classe pequena ao lado dos controllers)

**infrastructure**

- `config/LoginRateLimitProperties.java`
- `config/SignupRateLimitProperties.java`
- `repository/relational/JdbcLoginAttemptAdapter.java` — um `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING` por incremento, no estilo de `JdbcDestinationQuotaAdapter`
- `resources/application.yaml` — defaults acima
- `resources/messages.properties` — chaves novas
- `db/migration/V46__login_attempt.sql` — tabela `registration.login_attempt` (`scope` EMAIL\|IP\|SIGNUP_IP, `attempt_key`, `failure_count`, `window_started_at`, `locked_until`, PK `(scope, attempt_key)`). Sem email em log. Sem senha. Sem segredo. Índice em `locked_until` para limpeza preguiçosa na leitura.

**docs**

- `docs/changes/YYYY-MM-DD-login-rate-limit.md` — mudança de segurança, contrato HTTP e migration (`.cursor/rules/documentation.mdc`)

**testes** (Postgres real + Flyway, `PostgresItSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham os critérios da issue)

- `LoginRateLimitIT` — bloqueio após 5 falhas no email; 429 idêntico para email inexistente; `Retry-After` presente; desbloqueio após o lockout (janela/lockout curtos via propriedade de teste, **sem** Awaitility de 15 min); login bem-sucedido zera o email; IP continua bloqueado após sucesso de outro email; 422 não incrementa; 401 de API token não incrementa; senha correta durante bloqueio → 429; abaixo do teto continua 401; `CF-Connecting-IP` vira a chave quando presente; `X-Forwarded-For` forjado à esquerda **não** vira a chave; restart da JVM (novo contexto Spring no mesmo Postgres) não libera bloqueio vigente; `enabled=false` volta ao 401 da #72
- `SignupRateLimitIT` — teto só por IP em `POST /v1/users`; 201/409 abaixo do teto; 422 não incrementa; 429 + `Retry-After` no estouro; contador de login e de signup independentes
- `LoginRateLimitConcurrencyIT` — dispara tentativas paralelas contra Postgres real no mesmo email (e, noutro caso, no mesmo IP) e afirma que nenhuma escapa da contagem: o número de falhas registradas é o número de tentativas que passaram da guarda, e o teto dispara
- `LoginServiceTest` — unidade com `LoginAttemptPort` mockado: bloqueio não chama `UserRepository` nem `PasswordHasher`; falha incrementa; sucesso reseta só o email. Não substitui o IT.
- `AuthControllerTest` — 429 com use case mockado lançando a exception; assinatura nova do use case
- `UserControllerTest` — 429 de signup com use case mockado
- `ClientIpResolverTest` — `CF-Connecting-IP` presente; fallback `getRemoteAddr()`; `X-Forwarded-For` ignorado
- `OpenApiDocsSmokeTest` — 429 no login e no signup
- ITs já existentes (`LoginAuthIT`, `LoginAuthApiTokenIT`, `LoginMainConfigIT`) continuam verdes: emails únicos e isolamento/limpeza de `registration.login_attempt` (ou `CF-Connecting-IP` distinto) para o teto de IP 20 e o teto de signup 10 não vazarem entre testes no MockMvc (`getRemoteAddr()` = `127.0.0.1`)
- `ArchitectureFitnessTest` continua verde
- `./mvnw clean verify` verde

**fora do Landing**

- Qualquer arquivo da #75 (validador de senha, `UserRequest`/`CreateCuratorRequest` de complexidade, bootstrap da senha inicial, README da regra)
- Redis, Render Key Value, CAPTCHA, WAF, alteração de `render.yaml` além de env opcional
- Edição de V1–V45
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Segredo em código ou migration

## Criteria

1. Após 5 falhas seguidas no mesmo email dentro da janela de 15 minutos, o próximo `POST /v1/auth/login` responde **429** com `Retry-After` inteiro ≥ 1, inclusive se a senha enviada estiver correta. Lockout de 15 minutos.
2. Após 20 falhas no mesmo IP contra emails diferentes, o IP fica bloqueado com o mesmo 429 + `Retry-After`.
3. Email inexistente e email existente, ambos bloqueados, devolvem **status, corpo e cabeçalhos iguais**. A mensagem não cita email nem existência de conta.
4. Abaixo do teto, falha de credencial continua **401** genérico (`error.auth.invalid.credentials`), igual à #72.
5. Login bem-sucedido zera o contador **daquele email** e **não** zera o contador do IP; a próxima falha isolada no email volta a 401, não a 429.
6. Passado o lockout, o login válido volta a **200** e o bloqueio some sem intervenção manual.
7. Corpo inválido (**422**) e API token ausente (**401** do filtro) **não** incrementam contador.
8. Limites, janela, lockout e `enabled` lêem `voy.security.login-rate-limit.*`. Com `enabled=false`, o login volta ao comportamento da #72.
9. Contadores e lockouts persistem no Postgres migrado (V46+). Restart da JVM no teste de integração não libera um bloqueio ainda vigente.
10. O IP da chave é `CF-Connecting-IP` quando o cabeçalho vem presente e não vazio; senão `request.getRemoteAddr()`. O valor mais à esquerda de um `X-Forwarded-For` enviado pelo cliente **não** entra na chave.
11. OpenAPI do login e do signup declara 429. `./mvnw clean verify` verde. ITs da issue contra Postgres real + Flyway, sem repositório em memória e sem Mockito como única prova.
12. Nenhum arquivo da política de senha (#75) é alterado. Nenhuma migration V1–V45 é editada. Código e migrations novas não trazem segredo.
13. O bloqueio de email e de IP é checado **antes** da busca do usuário e **antes** do bcrypt.
14. Cada incremento usa um único `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING`. IT de concorrência dispara tentativas paralelas contra Postgres real e afirma que nenhuma escapa da contagem.
15. `POST /v1/users` tem teto próprio só por IP, separado dos contadores de login. Estouro → 429 + `Retry-After` com chave `error.auth.signup.too.many.attempts`. 422 de signup não incrementa.
16. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
17. `LoginAuthIT`, `LoginAuthApiTokenIT` e `LoginMainConfigIT` continuam verdes com o limite ligado nos defaults de produção.

## Decisões acordadas

Fechadas em 24/12/2026. Criteria 1–17 assumem estes valores. Não há decisão em aberto.

### A. Limites, janela, lockout e configurabilidade

5 falhas por email e 20 por IP numa janela de 15 minutos. Lockout de 15 minutos. 429 com `Retry-After`. Corpo idêntico exista ou não o email. Valores configuráveis em `voy.security.login-rate-limit.*`. Abaixo do teto permanece o 401 genérico. 422 de validação não conta.

### B. Onde vivem os contadores

Contadores e lockouts no Postgres, migration nova V46+. V1–V45 já aplicadas e nunca editadas. Sem Redis.

### C. Signup público

Login aplica os dois tetos, email e IP. `POST /v1/users` ganha teto próprio, separado, só por IP. Rotas autenticadas de admin/curadoria ficam de fora.

### D. IP do cliente

`CF-Connecting-IP` quando presente; senão `request.getRemoteAddr()`. Nunca confiar no leftmost de `X-Forwarded-For`. Sem modo `render` / `remote-addr` e sem `server.forward-headers-strategy=framework`.

### E. O que o login bem-sucedido zera

Só o contador daquele email. O contador do IP permanece.

### F. Quando checar o bloqueio

Antes da busca do usuário e antes do bcrypt.

### G. Corrida

Incremento num único `INSERT ... ON CONFLICT ... DO UPDATE ... RETURNING`. IT de concorrência com tentativas paralelas contra Postgres real afirma que nenhuma escapa da contagem.

## Fora de escopo

- Implementar neste passo de plano; `/speckit.tasks`; `/speckit.implement` nesta sessão de checks.
- Política de senha (#75) e qualquer commit em `feat/75-strong-password-policy`.
- Abrir cadastro público (só o limite que essa abertura exige).
- CAPTCHA, notificação de bloqueio, desbloqueio manual pelo admin, retenção LGPD além de não logar email/IP em claro nas mensagens de erro.
- Pull request, merge, comentário em issue.

## Próximo passo

`/speckit.lean-checks` deriva `specs/73-login-rate-limit/checks.md`. Implementação numa sessão seguinte. Antes de qualquer PR da #73: esperar a #75 entrar em `develop` e mergear `develop` nesta branch.
