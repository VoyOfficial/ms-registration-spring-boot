# Limitar tentativas de login (Issue #73)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #73 (sem comentários) + decisões L9/L10/L12/L13/L14 da #72 + login já em `develop` (`POST /v1/auth/login`). A #75 (senha forte) corre em paralelo em `feat/75-strong-password-policy` e **não entra neste plano**.
> Branch: `plan/73-login-rate-limit`. Slug: `specs/73-login-rate-limit/plan.md`.
> Feedforward: Work Item `ISSUE-73` e sessão da #73 **não existem** em `docs/obsidian/`. Parent: `ISSUE-72` (login mergeado). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.

## Problem

Quem sofre: o admin, os curadores e, depois da abertura do signup, qualquer usuário comum. Hoje `POST /api/registration/v1/auth/login` aceita tentativas ilimitadas de email + senha. A resposta 401 é genérica (L9), mas um atacante ainda pode testar senhas em série, inclusive contra emails que não existem. A #72 adiou o limite de propósito (L10) porque no lançamento só o admin e os 4 curadores entram; a #73 precisa estar no ar **antes** de abrir o cadastro público (L14).

Verdade desejada: depois de N falhas seguidas por email **e** por IP, o login responde **429** com `Retry-After`, com o mesmo corpo para email existente e inexistente. Um login bem-sucedido zera o contador daquele email. Os limites ficam em propriedade. Os contadores sobrevivem a restart e a spin-down do plano free do Render.

## Flow

1. Cliente chama `POST /api/registration/v1/auth/login` com `{ "email", "password" }`. Com `REQUIRE_API_TOKEN=true`, o `ApiAccessTokenFilter` exige `Authorization: Bearer` **antes** de qualquer limite. Token de API ausente continua **401**, sem incrementar contador.
2. Corpo inválido (email/senha ausentes ou email malformado) continua **422**. Não conta como falha de login.
3. `AuthController` resolve o IP do cliente (ver decisão D) e chama `LoginUseCase.login(email, password, clientIp)`.
4. `LoginService`:
   - Normaliza o email com `EmailNormalizer` (já usado no login).
   - Consulta `LoginAttemptPort`: se o email **ou** o IP estiver bloqueado, lança `TooManyLoginAttemptsException` com os segundos restantes. **Não** consulta o usuário e **não** roda bcrypt.
   - Segue o fluxo atual: busca por email, bcrypt dummy se o usuário não existe ou não tem hash, `InvalidCredentialsException` genérica se a senha não bate.
   - Falha de credencial: incrementa o contador do email normalizado **e** o do IP, na mesma janela. Se algum dos dois atingir o teto, o bloqueio começa agora.
   - Sucesso: zera o contador **daquele email**. O contador do IP **não** zera (ver decisão E). Emite o JWT de 1 h como hoje.
5. `ExceptionHandlerAdvice` mapeia `TooManyLoginAttemptsException` para **429**, corpo `StandardError` com chave `error.auth.too.many.attempts`, cabeçalho `Retry-After` em segundos (inteiro ≥ 1). O corpo é idêntico para email existente e inexistente. Sem email, sem senha, sem dizer qual teto (email ou IP) disparou.
6. Enquanto o bloqueio vale, até a senha correta recebe **429**. Depois da janela/lockout, o próximo login válido volta a **200**.
7. Signup `POST /v1/users` (se a decisão C for a recomendada): o mesmo resolvedor de IP; teto **por IP** de tentativas de cadastro (sucesso ou 409). Estouro → **429** + `Retry-After`, chave própria. Não reutiliza o contador de falha de login.

## Impact

**Muda**

- Login passa a recusar rajadas de senha errada por email e por IP.
- Contrato do login ganha **429** + `Retry-After`.
- `LoginUseCase` passa a receber o IP já resolvido (o domínio não lê cabeçalho HTTP).
- Tabela nova de tentativas (Flyway **V46+**; V1–V45 intactas).
- OpenAPI do login (e do signup, se C aplicar) documenta 429.

**Não muda**

- 200 com `{ "token" }`, 401 genérico, 422 de corpo inválido, JWT em `X-User-Token`, papéis lidos do banco, bcrypt custo 12, dummy hash quando o email não existe.
- `POST /v1/admin/curators`, rotas de curadoria, nearby/search/discover.
- Política de senha da #75: nenhum arquivo de validação de senha, README de complexidade ou bootstrap `ADMIN_INITIAL_PASSWORD` entra neste trabalho.
- App mobile. Refresh, logout, CAPTCHA, lista de IPs bloqueados na mão.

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
| `UserRegistryUseCase` / `UserController` | **Editar só se C aplicar o limite ao signup** |
| `LoginAttemptPort` | **Criar** (domínio) |
| `JdbcLoginAttemptAdapter` | **Criar** (infrastructure, JDBC como a quota) |
| `TooManyLoginAttemptsException` | **Criar** |
| `ClientIpResolver` | **Criar** na camada `application` (ou `infrastructure.config`); o domínio só recebe `String` |
| `LoginRateLimitProperties` | **Criar** em `infrastructure.config`, prefixo `voy.security.login-rate-limit` |
| Flyway | **Criar** `V46__login_attempt.sql` (ou o próximo livre se a #75 gravar migration antes) |
| Redis / Key Value / Bucket4j / filtro servlet genérico | **Não criar** nesta entrega |

Busca de reuso: não há `RateLimit`, `Retry-After` nem leitura de `X-Forwarded-For` no código. O 429 que existe hoje é só `OverQueryLimitApiClientException` (Google) e **não** serve de contrato para login.

## Surface

Contexto: `/api/registration`.

**`POST /v1/auth/login`** (público em relação ao JWT; API token se `REQUIRE_API_TOKEN=true`)

| Status | Quando | Corpo / cabeçalho |
| --- | --- | --- |
| 200 | Credencial válida e nenhum bloqueio ativo | `{ "token": "<jwt>" }` |
| 401 | Email desconhecido, senha errada ou usuário sem hash, **abaixo** do teto | `StandardError`, `error.auth.invalid.credentials`. Idêntico nos três casos. |
| 422 | Corpo inválido | `StandardError` de validação. Não incrementa contador. |
| 429 | Email ou IP bloqueado | `StandardError`, `error.auth.too.many.attempts`. `Retry-After: <segundos>`. Mesmo corpo se o email existe ou não. Sem `WWW-Authenticate`. |

**`POST /v1/users`** (somente se a decisão C incluir o signup)

| Status | Quando |
| --- | --- |
| 201 / 409 / 422 | Como hoje |
| 429 | IP acima do teto de cadastro. `Retry-After`. Chave `error.auth.signup.too.many.attempts`. O 409 de email já existente **continua** 409 abaixo do teto (enumeração residual; o limite reduz o volume). |

i18n novo:

- `error.auth.too.many.attempts` — mensagem genérica, sem email e sem “conta bloqueada”.
- `error.auth.signup.too.many.attempts` — só se o signup entrar.

Propriedades (defaults da recomendação A; todas configuráveis):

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
    client-ip:
      mode: render   # render | remote-addr
```

Env correspondentes (`VOY_LOGIN_RATE_LIMIT_*`, etc.) só se o time quiser override no Render; o yaml já lê `${...:default}` no padrão do serviço. Sem segredo novo.

OpenAPI: `AuthController` (e `UserController` se C) declara 429 + cabeçalho `Retry-After`. `OpenApiDocsSmokeTest` passa a exigir `responses.429` no login.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `usecase/LoginUseCase.java` — `login(String email, String password, String clientIp)`
- `service/LoginService.java` — guarda, incremento, reset do email
- `ports/LoginAttemptPort.java` — `boolean isBlocked(...)`, `void recordFailure(...)`, `void resetEmail(...)`, `int retryAfterSeconds(...)` (assinatura fecha na implementação; o porto não conhece HTTP)
- `exception/TooManyLoginAttemptsException.java` — carrega `retryAfterSeconds`, chave i18n
- `usecase/UserRegistryUseCase.java` + `service/UserRegistryService.java` — só se C incluir signup

**application**

- `controller/AuthController.java` — resolve IP, passa ao use case; OpenAPI 429
- `controller/UserController.java` — só se C incluir signup
- `advice/ExceptionHandlerAdvice.java` — 429 + `Retry-After` (hoje 712 linhas; o handler novo cabe no teto de 1000)
- `ClientIpResolver` (classe pequena ao lado dos controllers)

**infrastructure**

- `config/LoginRateLimitProperties.java` (e signup, se C)
- `repository/relational/JdbcLoginAttemptAdapter.java` — upsert atômico no estilo de `JdbcDestinationQuotaAdapter`
- `resources/application.yaml` — defaults acima
- `resources/messages.properties` — chaves novas
- `db/migration/V46__login_attempt.sql` — tabela `registration.login_attempt` (`scope` EMAIL\|IP\|SIGNUP_IP, `attempt_key`, `failure_count`, `window_started_at`, `locked_until`, PK `(scope, attempt_key)`). Sem email em log. Sem senha. Índice em `locked_until` para limpeza preguiçosa na leitura.

**testes** (Postgres real + Flyway, `PostgresItSupport` / `IT_DATASOURCE_*`; H2 e Mockito sozinhos **não** fecham os critérios da issue)

- `LoginRateLimitIT` — bloqueio após N falhas; 429 idêntico para email inexistente; `Retry-After` presente; desbloqueio após a janela (janela curta via propriedade de teste, **sem** Awaitility de 15 min); login bem-sucedido zera o email; IP continua bloqueado após sucesso de outro email; 422 não incrementa; 401 de API token não incrementa; senha correta durante bloqueio → 429
- `LoginRateLimitConcurrencyIT` — duas falhas simultâneas no mesmo email não perdem incremento (upsert)
- `LoginServiceTest` — unidade com `LoginAttemptPort` mockado: bloqueio não chama `UserRepository`; falha incrementa; sucesso reseta email
- `AuthControllerTest` — 429 no slice com use case mockado lançando a exception
- `ClientIpResolverTest` — modo `render` vs `remote-addr`; X-Forwarded-For forjado à esquerda **não** vira a chave
- `OpenApiDocsSmokeTest` — 429 no login
- Signup IT só se C incluir signup
- `ArchitectureFitnessTest` continua verde
- `./mvnw clean verify` verde

**fora do Landing**

- Qualquer arquivo da #75 (validador de senha, `UserRequest`/`CreateCuratorRequest` de complexidade, bootstrap da senha inicial, README da regra)
- Redis, Render Key Value, CAPTCHA, WAF, alteração de `render.yaml` além de env opcional
- Edição de V1–V45
- Comentário ou javadoc que explique comportamento

## Criteria

1. Após N falhas seguidas no mesmo email (default 5) dentro da janela, o próximo `POST /v1/auth/login` responde **429** com `Retry-After` inteiro ≥ 1, inclusive se a senha enviada estiver correta.
2. Após M falhas no mesmo IP (default 20) contra emails diferentes, o IP fica bloqueado com o mesmo 429 + `Retry-After`.
3. Email inexistente e email existente, ambos bloqueados, devolvem **status, corpo e cabeçalhos iguais**. A mensagem não cita email nem existência de conta.
4. Abaixo do teto, falha de credencial continua **401** genérico (`error.auth.invalid.credentials`), igual à #72.
5. Login bem-sucedido zera o contador **daquele email**; a próxima falha isolada volta a 401, não a 429.
6. Passada a janela/lockout, o login válido volta a **200** e o bloqueio some sem intervenção manual.
7. Corpo inválido (**422**) e API token ausente (**401** do filtro) **não** incrementam contador.
8. Limites, janela, lockout e `enabled` lêem `voy.security.login-rate-limit.*`. Com `enabled=false`, o login volta ao comportamento da #72.
9. Contadores persistem no Postgres migrado (V46+). Restart da JVM no teste de integração não libera um bloqueio ainda vigente.
10. O IP usado na chave **não** é o valor mais à esquerda de um `X-Forwarded-For` enviado pelo cliente.
11. OpenAPI do login declara 429. `./mvnw clean verify` verde. ITs da issue contra Postgres + Flyway, sem repositório em memória.
12. Nenhum arquivo da política de senha (#75) é alterado. Nenhuma migration V1–V45 é editada.

## Decisões em aberto

Cada item abaixo precisa de revisão humana **antes** de `/speckit.lean-checks`. A recomendação é o default deste plano; Criteria 1–12 assumem essas recomendações.

### A. Limites, janela, lockout e configurabilidade

A issue cita “5 falhas por email em 15 minutos e 20 por IP” e “N falhas seguidas”. Falta fechar números, se o bloqueio dura a janela ou um lockout à parte, e se isso é propriedade.

1. **Defaults da issue, tudo em propriedade.** Email 5 / IP 20 / janela 15 min / lockout 15 min. `voy.security.login-rate-limit.*` com esses defaults. ITs baixam N e a janela.
2. **Números fixos no código.** Mesmos 5 / 20 / 15 min, sem propriedade. ITs ficam lentos ou acoplados a Awaitility.
3. **Mais folgado no lançamento.** Email 10 / IP 50 / 15 min, porque hoje só 5 pessoas entram; apertar quando o signup abrir.

**Recomendação: 1.** Os números da issue são o ponto de partida usual contra força bruta online com bcrypt 12. Propriedade permite IT com janela de segundos e ajuste no Render sem redeploy de regra. Lockout igual à janela evita um quarto relógio. “Seguidas” = falhas dentro da janela corrente; sucesso do email zera só esse email.

### B. Onde vivem os contadores

Hoje o Render free roda **uma** instância Docker. O plano free hiberna após 15 min. Há um Postgres. Não há Key Value no `render.yaml`.

1. **Memória da instância** (`ConcurrentHashMap`). Simples. Some no spin-down, no deploy e se um dia houver 2 instâncias. O atacante espera a hibernação.
2. **Postgres** (tabela `login_attempt`, upsert atômico como `google_call_usage`). Sobrevive a restart e spin-down; funciona com 1 ou N instâncias; o IT já exige Postgres + Flyway.
3. **Cache externo** (Render Key Value / Redis). Bom se houver várias instâncias e volume alto. Serviço novo, custo, e o free atual não tem esse store.

**Recomendação: 2.** Uma instância não torna a memória segura: o spin-down do free apaga o bloqueio. Postgres já é dependência dura. Key Value fica para quando houver escala horizontal de verdade (a própria Render recomenda store distribuído **nesse** caso).

### C. Signup público e outras rotas sensíveis

A #73 pede para avaliar o mesmo limite no signup. `POST /v1/users` hoje devolve 409 se o email existe (enumeração). `POST /v1/admin/curators` já exige admin autenticado.

1. **Só o login.** Signup e admin ficam como estão. A abertura do cadastro público continua com enumeração e criação em massa por IP.
2. **O mesmo teto de falha de login no signup.** Mistura falha de senha com 201/409 de cadastro; um login bloqueado impediria cadastro e vice-versa, sem ganho claro.
3. **Login com teto email+IP; signup com teto só por IP** (defaults 10 tentativas / 15 min, propriedade própria). Admin/curadoria de fora: já pedem JWT.

**Recomendação: 3.** O signup precisa de limite antes de abrir ao público (L14), mas o evento não é “senha errada”. Teto por IP no `POST /v1/users` corta criação em massa e reduz enumeração por 409. Não aplicar o contador de login às rotas autenticadas.

### D. IP do cliente atrás do proxy do Render

Sem leitura correta, o limite por IP ou conta o proxy (todo mundo no mesmo balde) ou aceita IP forjado (o atacante troca de “IP” a cada request). Render documenta `X-Forwarded-For`. O tráfego público passa pela Cloudflare. Relatos de campo no Render: o cliente pode prefixar `X-Forwarded-For`; a Cloudflare **acrescenta** o IP real e preenche `CF-Connecting-IP` (spoof desse cabeçalho leva 403 na borda). Localmente e no MockMvc esses cabeçalhos não existem.

1. **Só `request.getRemoteAddr()`.** No Render isso é o proxy. Um único balde para todos, ou bloqueio inútil.
2. **Primeiro IP de `X-Forwarded-For`.** É o que um cliente malicioso escreve. Fura o limite por IP.
3. **Modo `render`:** usar `CF-Connecting-IP` quando vier preenchido; senão `getRemoteAddr()`. Modo `remote-addr` (default local/teste): só `getRemoteAddr()`. Não confiar no leftmost de `X-Forwarded-For`. Não ligar `server.forward-headers-strategy=framework` sem lista de proxies — o Boot 2.7 aceitaria o cabeçalho inteiro.

**Recomendação: 3.** Fecha o furo de spoof e o balde único do proxy. ITs de IP usam `remote-addr` (MockMvc) **e** um caso que envia `X-Forwarded-For: 203.0.113.9` e prova que a chave **não** muda. Confirmar no deploy Render, uma vez, que `CF-Connecting-IP` chega preenchido; se a borda um dia deixar de enviá-lo, o fallback é `remoteAddr` (degrada para o IP do proxy, não para um IP forjado).

### E. O que o login bem-sucedido zera

A issue pede “contador zerado depois de um login bem-sucedido”, sem dizer se é o email, o IP, ou os dois.

1. **Zera email e IP.** Um atacante com uma conta válida no mesmo IP limpa o teto de IP e segue tentando outras contas.
2. **Zera só o email.** O IP segue bloqueado até o fim da janela, mesmo depois de um login válido de outra conta nesse IP.
3. **Não zera nada; só a janela expira.** Pune o usuário legítimo que errou a senha e depois acertou, dentro dos N.

**Recomendação: 2.** Cumpre o critério da issue no identificador da conta e impede o reset barato do teto de IP.

### F. Quando checar o bloqueio em relação ao bcrypt

1. **Antes** de buscar usuário e de rodar bcrypt. Request bloqueada é barata; o 429 não depende de o email existir.
2. **Depois** do 401. Mantém o custo de bcrypt em toda tentativa, inclusive já bloqueada; facilita esgotar CPU no free tier.
3. **Antes**, mas ainda rodar o dummy hash “para timing”. Gasta o mesmo CPU que o ataque quer.

**Recomendação: 1.** Abaixo do teto o dummy hash da #72 continua. Acima do teto, 429 imediato e idêntico para qualquer email.

### G. Corrida entre instâncias / threads

Dois POSTs simultâneos no mesmo email podem ler `failure_count = 4` e ambos gravarem 5, ou ambos passarem.

1. **Upsert atômico** `INSERT … ON CONFLICT DO UPDATE … RETURNING`, no mesmo estilo de `JdbcDestinationQuotaAdapter`.
2. **Lock pessimista** (`SELECT … FOR UPDATE`) por chave.
3. **Sem transação**; aceitar estouro ocasional de 1–2 tentativas.

**Recomendação: 1.** Já há precedente no serviço, cabe no Postgres, e o IT de concorrência prova o teto.

## Fora de escopo

- Implementar neste passo; `/speckit.lean-checks`; `/speckit.tasks`; `/speckit.implement`.
- Política de senha (#75) e qualquer commit em `feat/75-strong-password-policy`.
- Abrir cadastro público (só o limite que essa abertura exige).
- CAPTCHA, notificação de bloqueio, desbloqueio manual pelo admin, retenção LGPD além de não logar email/IP em claro nas mensagens de erro.
- Pull request, merge, comentário em issue.

## Próximo passo

Revisão humana deste `plan.md`, sobretudo as decisões A–G. Depois, numa **outra** sessão: `/speckit.lean-checks`.
