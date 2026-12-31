# Reset da senha do admin quando o login diverge de `ADMIN_INITIAL_PASSWORD` (Issue #83)

> Formato: `/speckit.lean-plan` (Problem · Flow · Impact · Relations · Surface · Landing · Criteria).
> Base: issue #83 (QA 31/12/2026 contra produção no Render, `develop` @`6fcf079`) + decisões da #72 (L6, L9, L11, L12, L13, criação do admin) + #73 (A–G) + #75 (política de senha no bootstrap).
> Branch: `fix/83-admin-login`. Slug: `specs/83-admin-login/plan.md`.
> Feedforward: Work Item `ISSUE-83` **não existe**. Sessão Obsidian da #83 **não existe**. Parent: `ISSUE-72` (login mergeado). Constituição em `.specify/memory/constitution.md` está no template vazio; os gates reais são `.cursor/rules/`.
> Irmãs #80–#99 da mesma QA correm em paralelo. Esta branch fica no escopo da #83. Overlap principal: **#99** (contrato do token no login). Também tocam login/admin: #88 (422 antes de 401 nas rotas protegidas) e #89 (dedup). Esta issue **não** altera o contrato HTTP do login nem a ordem 401/422.
> Constituição / rejeições anteriores: sem coluna `is_admin`, sem tabela `admin`, sem curador por signup público ou seed, sem CPF/OTP/login social.

## Problem

Quem sofre: o admin (e o QA) que precisa entrar para usar as rotas de admin e de curadoria. Em produção, `POST /api/registration/v1/auth/login` com `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD` devolve **401** `Invalid email or password`.

Causa no código atual (`AdminBootstrap`, linhas 46–51): o bootstrap só **cria** o admin quando o email ainda não existe **e** ainda não há papel ADMIN. Se o admin já existe, o runner retorna sem olhar o hash. `ADMIN_INITIAL_PASSWORD` (e `ADMIN_EMAIL`) passam a ser só variáveis de primeira criação. Qualquer mudança posterior no Render deixa o hash gravado diferente do valor configurado. Não há endpoint, comando nem flag de reset. `UserRepository` não atualiza senha nem email.

Verdade desejada: o operador consegue realinhar a credencial do único admin com as variáveis de ambiente, de forma explícita, sem senha em migration, sem hash no repositório e sem o valor em log. Depois do reset, o login com `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD` devolve **200** e o JWT. Sem a flag de reset, o bootstrap continua idempotente como na #72/#75: admin existente não tem a senha reescrita a cada subida (o plano free do Render reinicia após idle).

## Flow

1. Operador no Render define `ADMIN_EMAIL` e `ADMIN_INITIAL_PASSWORD` (já existentes) e liga `ADMIN_PASSWORD_RESET=true`. Reinicia o serviço. Segredos só em env; nenhum valor entra em yaml versionado, migration ou log.
2. Na subida, `AdminBootstrap` lê `voy.security.admin.email`, `voy.security.admin.initial-password` e `voy.security.admin.password-reset` (default `false`).
3. Sem email ou sem senha: o runner não cria e não reseta (igual à #72).
4. Flag de reset **desligada** (default): fluxo atual. Email já existe → retorna. Já existe ADMIN → retorna. Senha fraca e ainda não há admin → não cria e loga o aviso da #75, sem o valor. Senão cria o admin com bcrypt custo 12 e atribui ADMIN.
5. Flag de reset **ligada**:
   - Localiza o único usuário com papel ADMIN (`RoleRepository`, leitura no banco, L6). Não usa coluna `is_admin` nem tabela `admin`.
   - Se ainda não há ADMIN: cai no fluxo de criação do passo 4 (a flag não inventa um segundo admin).
   - Se `ADMIN_INITIAL_PASSWORD` falha em `PasswordPolicy`: **não** altera hash nem email; loga aviso sem o valor; o hash antigo permanece.
   - Se `ADMIN_EMAIL` normalizado já pertence a **outro** usuário: **não** altera hash nem email; loga aviso sem email e sem senha.
   - Caso contrário, numa transação: grava o email normalizado no admin (cobre troca de `ADMIN_EMAIL`) e grava o novo hash bcrypt de `ADMIN_INITIAL_PASSWORD`. Se o hash atual já confere com a senha configurada **e** o email já é o configurado, não regrava (reset idempotente; spin-down do Render com a flag ainda ligada não troca o salt a cada cold start).
   - Zera o contador de login **só do email** antigo e do email novo (`LoginAttemptPort.resetEmail`), para o 401 da QA não deixar o admin em 429. O contador de IP da #73 **não** zera (decisão E da #73).
   - Log de sucesso sem email, sem senha e sem hash.
6. Operador desliga `ADMIN_PASSWORD_RESET` e reinicia de novo, para o próximo boot voltar ao modo só-criação.
7. Cliente chama `POST /api/registration/v1/auth/login` com o email e a senha agora alinhados. Abaixo do teto da #73, credencial válida → **200** com o corpo que o login já devolve hoje. Credencial ainda divergente → **401** genérico (L9). Esta issue **não** decide se o JWT sai no corpo ou em `X-User-Token` (**#99**).

Erro e status do login permanecem os da #72/#73: 401 genérico, 422 de corpo inválido, 429 + `Retry-After`. O reset não tem contrato HTTP próprio.

## Impact

**Muda**

- Existe um reset explícito da credencial do admin já existente, disparado por `ADMIN_PASSWORD_RESET=true` na subida.
- O reset pode atualizar email e hash do único ADMIN, aplica `PasswordPolicy`, e limpa o lockout de email da #73 daquele admin.
- README e `docs/remote-deploy.md` passam a dizer como trocar a senha (e o email) do admin em produção.
- `render.yaml` declara `JWT_HMAC_SECRET`, `ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD` e `ADMIN_PASSWORD_RESET` com `sync: false` (nomes só; nenhum valor).

**Não muda**

- Criação inicial do admin, idempotência sem a flag, skip sem variáveis, recusa de senha fraca quando ainda não há admin (#72/#75).
- `POST /v1/auth/login`: 200/401/422/429, bcrypt 12, dummy hash, 401 genérico, papéis lidos do banco, JWT 1 h. O formato da resposta 200 fica como está; a #99 é dona desse contrato.
- `POST /v1/users`, `POST /v1/admin/curators`, tetos da #73, política de senha da #75 no login (login continua aceitando hash legado).
- Schema: nenhuma migration. V1–V46 intactas. Sem `is_admin`, sem tabela `admin`.
- Refresh, logout, invalidação de JWT já emitido (L5: token de 1 h; um JWT antigo vale até expirar).
- Reset de senha de curador ou de usuário comum.
- App mobile.

**Ordem de integração**

- Implementar só nesta branch, a partir de `develop` @`6fcf079`.
- Se outra irmã adicionar `V47` antes do merge, esta issue continua sem migration.
- Antes de qualquer PR futuro: mergear `develop` se a #99 (ou outra irmã de login) já tiver entrado, e preservar o contrato HTTP que `develop` tiver nesse momento. Esta sessão **não** abre PR.

## Relations

| Peça | Reuso vs criação |
| --- | --- |
| `AdminBootstrap` | **Editar** — flag de reset; continua `ApplicationRunner` na infrastructure |
| `PasswordPolicy` | **Reuso** — mesma regra da #75 no reset |
| `PasswordHasher` / `BcryptPasswordHasher` | **Reuso** — hash custo 12 e `matches` para o reset idempotente |
| `EmailNormalizer` | **Reuso** |
| `UserRepository` / `RelationalUserRepository` | **Editar** — atualizar email e `password_hash` do admin já persistido. `saveUser` hoje monta `UserModel` e serve para insert; um update parcial apagaria colunas. Não reusar `saveUser` para o reset |
| `RoleRepository` / `RelationalRoleRepository` | **Editar** — localizar o `user_id` do único ADMIN |
| `LoginAttemptPort.resetEmail` | **Reuso** — limpar lockout de email após reset bem-sucedido |
| `LoginService` / `AuthController` / `LoginResponse` | **Intocado** — contrato do login é da #99 |
| `ResetAdminCredentialsUseCase` + `ResetAdminCredentialsService` | **Criar** no domain — regra de reset (política, conflito de email, hash, limpeza do contador). O bootstrap só orquestra env e chama o use case |
| `AdminBootstrap` lendo `@Value` | **Reuso de padrão** — mesmo estilo das propriedades atuais |
| Flyway | **Nenhuma** migration. V1–V46 intactas |
| Endpoint HTTP de reset, CLI, `is_admin`, tabela `admin` | **Não criar** |

Busca de reuso: não há `updatePassword`, `password-reset` nem leitura de `ADMIN_PASSWORD_RESET`. O único escritor de hash do admin é o bootstrap na criação. `LoginAttemptPort.resetEmail` já existe e zera só o email.

## Surface

Contrato HTTP novo: **nenhum**.

Login continua:

`POST /api/registration/v1/auth/login`

| Status | Quando |
| --- | --- |
| 200 | Credencial válida. Corpo e cabeçalhos **iguais aos de `develop` hoje**. A #99 decide se o JWT fica no campo `token` ou em `X-User-Token`. Esta issue não mexe em `AuthController` nem em `LoginResponse`. |
| 401 | Email desconhecido, senha errada ou hash divergente, abaixo do teto. `error.auth.invalid.credentials`. |
| 422 | Corpo inválido. |
| 429 | Teto da #73. |

Reset (só env, na subida):

| Variável | Efeito |
| --- | --- |
| `ADMIN_EMAIL` | Email alvo do admin. Sem ela e sem a senha, bootstrap não cria e reset não altera. |
| `ADMIN_INITIAL_PASSWORD` | Senha que o reset grava como hash. Precisa atender à política da #75. |
| `ADMIN_PASSWORD_RESET` | Default `false`. `true` autoriza o reset do ADMIN já existente. |

Propriedades:

```yaml
voy:
  security:
    admin:
      email: ${ADMIN_EMAIL:}
      initial-password: ${ADMIN_INITIAL_PASSWORD:}
      password-reset: ${ADMIN_PASSWORD_RESET:false}
```

i18n HTTP novo: nenhum. Avisos de bootstrap continuam em log no padrão `ADMIN BOOTSTRAP - ...`, sem email, senha ou hash.

OpenAPI do login: **não** alterar nesta issue (overlap #99). README: a tabela de env ganha `ADMIN_PASSWORD_RESET` e a nota de que `ADMIN_INITIAL_PASSWORD` só vale na criação, salvo reset explícito. Seção curta “Trocar a senha do admin em produção”.

## Landing

Só o que a implementação cria ou edita. Sem código de produção neste passo.

**domain**

- `usecase/ResetAdminCredentialsUseCase.java` — `reset(String email, String rawPassword)`
- `service/ResetAdminCredentialsService.java` — localiza o ADMIN, aplica `PasswordPolicy`, recusa conflito de email, atualiza credencial, chama `resetEmail`
- `repository/UserRepository.java` — `updateEmail` e `updatePasswordHash` (nomes fecham na implementação; o contrato não devolve senha)
- `repository/RoleRepository.java` — localizar o usuário ADMIN

**application**

- nenhum controller novo. `AuthController` fica de fora (overlap #99)

**infrastructure**

- `config/security/AdminBootstrap.java` — lê a flag; criação inalterada quando a flag está desligada; com a flag, chama o use case
- `repository/relational/RelationalUserRepository.java` — updates pontuais de email e hash
- `repository/relational/RelationalRoleRepository.java` — `user_id` do ADMIN
- `resources/application.yaml` — `voy.security.admin.password-reset`

**docs / deploy**

- `README.md` — `ADMIN_PASSWORD_RESET` na tabela contínua de env; como resetar em produção; `ADMIN_INITIAL_PASSWORD` não reescreve hash sozinha
- `docs/remote-deploy.md` — `JWT_HMAC_SECRET`, `ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD`, `ADMIN_PASSWORD_RESET`; o procedimento de reset no Render (ligar flag, restart, login, desligar flag)
- `docs/changes/2026-12-31-admin-password-reset.md` — segurança e bootstrap (`.cursor/rules/documentation.mdc`)
- `render.yaml` — as quatro env com `sync: false`, sem valor

**testes** (Postgres real + Flyway, `PostgresItSupport` / `IT_DATASOURCE_*`; H2, repositório em memória e Mockito sozinhos **não** fecham a issue)

- `AdminBootstrapPasswordResetIT` — admin já existe com hash de outra senha; flag desligada → login com `ADMIN_INITIAL_PASSWORD` continua 401 e o hash não muda; flag ligada → hash novo bcrypt 12, login 200; segundo `run` com a flag ainda ligada não troca o hash se a senha já confere; logs sem a senha e sem o email
- `AdminBootstrapPasswordResetWeakIT` — flag ligada e senha fraca: hash antigo permanece, aviso sem o valor, login com a senha antiga ainda 200
- `AdminBootstrapPasswordResetEmailIT` — `ADMIN_EMAIL` novo, flag ligada: o ADMIN passa a autenticar no email novo; email antigo deixa de autenticar; se o email novo já é de outro usuário, nada muda
- `AdminBootstrapPasswordResetRateLimitIT` — email do admin bloqueado (contador EMAIL da #73); reset bem-sucedido zera esse email; login em seguida não leva 429 por esse email. Contador de IP intacto
- `AdminBootstrapIT`, `AdminBootstrapMissingEnvIT`, `AdminBootstrapWeakPasswordIT`, `AdminBootstrapExistingAdminWeakPasswordIT` — continuam verdes com a flag default `false`
- `ResetAdminCredentialsServiceTest` — unidade com repositórios e portas mockados: senha fraca não chama update; conflito de email não chama update; sucesso atualiza e reseta o email. Não substitui o IT
- `LoginAuthIT` / `LoginAuthApiTokenIT` / `LoginMainConfigIT` — continuam verdes; o 200 do login permanece o de `develop`
- `ArchitectureFitnessTest` continua verde
- `./mvnw clean verify` verde

**fora do Landing**

- `AuthController`, `LoginResponse`, OpenAPI do login, README/docs que a #99 for dona do contrato do token
- Ordem 401/422 das rotas de admin (#88) e o 400 do dedup (#89)
- Qualquer migration V1–V46 e qualquer `V47` (esta issue não precisa de schema)
- Endpoint HTTP de reset, CLI, refresh, logout, revogação de JWT
- Reset de curador ou usuário comum
- Coluna `is_admin`, tabela `admin`, seed de curador, CPF/OTP/login social
- Comentário ou javadoc que explique comportamento
- Arquivo com mais de 1000 linhas
- Senha, hash ou token real em código, teste versionado com segredo de produção, migration ou log

## Criteria

1. Com admin já existente e `ADMIN_PASSWORD_RESET` ausente ou `false`, mudar `ADMIN_INITIAL_PASSWORD` e reiniciar **não** altera o hash. Login com a senha nova continua **401** genérico; login com a senha antiga continua **200**.
2. Com admin já existente, hash divergente, senha nova forte e `ADMIN_PASSWORD_RESET=true`, a subida grava bcrypt custo 12. `POST /v1/auth/login` com `ADMIN_EMAIL` + `ADMIN_INITIAL_PASSWORD` passa a **200**. A senha antiga passa a **401**.
3. Reset com `ADMIN_INITIAL_PASSWORD` fraca **não** altera hash nem email, loga aviso sem o valor, e o login com a senha antiga permanece **200**.
4. Reset com `ADMIN_EMAIL` diferente atualiza o email do único ADMIN. Login no email novo com a senha configurada → **200**. Login no email antigo → **401**. Se o email novo já pertence a outro usuário, hash e emails ficam como estavam.
5. Sem ADMIN ainda, flag ligada cai na criação da #72/#75 (não duplica; senha fraca não cria). Sem `ADMIN_EMAIL` ou sem `ADMIN_INITIAL_PASSWORD`, reset não altera nada.
6. Logs de skip, conflito, senha fraca e sucesso do reset não contêm senha, hash nem email.
7. Reset bem-sucedido chama `resetEmail` no email antigo e no novo. Admin que estava em lockout de email consegue login após o reset, salvo lockout de IP ainda vigente.
8. Default da flag é `false`. `AdminBootstrapIT`, `AdminBootstrapMissingEnvIT`, `AdminBootstrapWeakPasswordIT` e `AdminBootstrapExistingAdminWeakPasswordIT` continuam verdes.
9. README e `docs/remote-deploy.md` documentam o reset em produção. A tabela de env do README permanece contínua e inclui `ADMIN_PASSWORD_RESET`. `render.yaml` lista as env de admin/JWT/reset com `sync: false` e sem valor.
10. Nenhuma migration V1–V46 é editada. Esta issue não adiciona migration. Código, yaml e docs não trazem senha nem hash reais.
11. `AuthController`, `LoginResponse` e o contrato 200 do login **não** mudam nesta branch (overlap #99).
12. ITs da issue contra Postgres real + Flyway. Mockito ou H2 sozinhos não fecham o critério. `./mvnw clean verify` verde.
13. Código de produção novo ou editado não traz comentário nem javadoc que explique comportamento. Nenhum arquivo do Landing passa de 1000 linhas.
14. Continua um único ADMIN, papel em `registration.role` / `registration.user_role`. Sem `is_admin`, sem tabela `admin`.

## Decisões em aberto

Marlon pediu execução autônoma. Cada item lista opções, a recomendação e a adoção. O texto adotado está em **Decisões acordadas**.

### A. Mecanismo de reset

1. Sincronizar o hash com `ADMIN_INITIAL_PASSWORD` em **toda** subida, sempre que o admin já existe.
2. Flag explícita `ADMIN_PASSWORD_RESET=true` na subida; default `false`.
3. Endpoint HTTP protegido (`POST /v1/admin/password` ou similar).

**Recomendação: 2.** O plano free do Render reinicia após idle; a opção 1 reescreveria a senha a cada cold start e faria de `ADMIN_INITIAL_PASSWORD` a senha viva para sempre, contra o desenho “initial” da #72 e contra o teste da #75 de admin existente com senha leftover. A opção 3 abre superfície HTTP nova, exige contrato, OpenAPI e autenticação, e o operador que perdeu a senha não consegue chamar um endpoint que pede a senha atual. A flag cabe no Dashboard do Render, sem SSH.

### B. Alvo do reset

1. Usuário cujo email é `ADMIN_EMAIL`.
2. Único usuário com papel ADMIN.
3. Exigir que email e papel coincidam; senão não fazer nada.

**Recomendação: 2.** A #83 cita mudança de `ADMIN_EMAIL` além da senha. Com a opção 1, trocar o email deixa o bootstrap sem criar (já existe ADMIN) e o login no email novo falha. A opção 3 trava o mesmo caso. L6: um único admin, papel no banco.

### C. Troca de `ADMIN_EMAIL`

1. Só junto com o reset (flag ligada): atualiza email e senha do ADMIN.
2. Sincronizar email em toda subida, mesmo com a flag desligada.
3. Fora de escopo: email do admin imutável após a criação.

**Recomendação: 1.** A causa provável da issue inclui email alterado. Sincronizar email em todo boot (2) muda identidade sem ação explícita. Imutável (3) deixa produção quebrada se o Dashboard já tiver outro `ADMIN_EMAIL`.

### D. Política de senha no reset

1. Aplicar `PasswordPolicy` da #75; senha fraca não altera o hash.
2. Aceitar qualquer senha não vazia no reset, como o login aceita hash legado.
3. Aplicar a política e, se falhar, derrubar a subida.

**Recomendação: 1.** Reset grava senha **nova**, então a regra da #75 vale. Login continua sem reaplicar a regra. Derrubar a subida (3) tira o serviço do ar no Render por uma env ruim.

### E. Lockout da #73 depois do reset

1. Reset bem-sucedido zera só o contador de email do admin (antigo e novo). IP permanece.
2. Não mexer em `login_attempt`. O operador espera o lockout de 15 minutos.
3. Zerar email e IP.

**Recomendação: 1.** A QA já tomou 401; cinco falhas no email do admin viram 429 e escondem o fix. A decisão E da #73 proíbe zerar IP no sucesso de login; o reset segue a mesma regra.

### F. Schema

1. Nenhuma migration; reusar `email` e `password_hash`.
2. `V47` com tabela de auditoria de reset.
3. `V47` com coluna de versão de credencial.

**Recomendação: 1.** O bug é divergência de hash/email já persistidos. Auditoria e versão não são pedidos da issue. V1–V46 ficam intactas.

### G. Contrato do login (#99)

1. Esta issue não altera `AuthController` / `LoginResponse`; o 200 permanece o de `develop`.
2. Esta issue passa o JWT para o header `X-User-Token` e esvazia o corpo.
3. Esta issue devolve o JWT no corpo e no header.

**Recomendação: 1.** A #99 é a dona do contrato. As 19 irmãs correm em paralelo; misturar o 200 aqui gera conflito de merge e mistura aceite.

### H. JWT já emitido depois do reset

1. Não revogar; o token de 1 h da #72 (L5) expira sozinho. Sem logout.
2. Introduzir denylist / versão de token no reset.
3. Encurtar o TTL só do admin.

**Recomendação: 1.** L5 fechou refresh e logout fora do lançamento. Revogação é agregado novo e não é preciso para o login 200 da #83.

### I. Flag esquecida em `true`

1. Reset idempotente: se email e senha já conferem, não regrava o hash. Documentar desligar a flag depois do login 200.
2. Recusar subir enquanto a flag estiver `true`.
3. Consumir a flag (one-shot) gravando um nonce no banco.

**Recomendação: 1.** One-shot (3) pede schema. Recusar subir (2) derruba produção se o operador esquecer a flag. Idempotência evita bcrypt e salt novo a cada spin-down; a senha só muda de novo se a env mudar com a flag ainda ligada — o README manda desligar.

### J. `render.yaml`

1. Declarar `JWT_HMAC_SECRET`, `ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD` e `ADMIN_PASSWORD_RESET` com `sync: false`, sem valor.
2. Não mexer no blueprint; só README.
3. Colocar defaults no yaml.

**Recomendação: 1.** O blueprint atual não lista essas chaves; o login de produção depende delas. `sync: false` pede o valor no Dashboard e não versiona segredo. Default no yaml (3) violaria L11.

## Decisões acordadas

Adotadas em 31/12/2026 para execução autônoma. Criteria 1–14 assumem estes valores.

### A. Mecanismo de reset

Flag explícita `ADMIN_PASSWORD_RESET` / `voy.security.admin.password-reset`, default `false`. Reset só na subida, só com a flag ligada. Sem endpoint HTTP e sem sincronizar a senha em todo boot.

### B. Alvo do reset

O único usuário com papel ADMIN, lido de `registration.user_role`. Sem `is_admin` e sem tabela `admin`.

### C. Troca de `ADMIN_EMAIL`

Com a flag ligada, o reset atualiza o email do ADMIN para `ADMIN_EMAIL` normalizado, além do hash. Sem a flag, email existente não muda.

### D. Política de senha no reset

`PasswordPolicy` da #75. Senha fraca: não altera credencial, aviso sem o valor, aplicação segue no ar.

### E. Lockout da #73 depois do reset

Reset bem-sucedido zera só o contador EMAIL do admin (email antigo e novo). Contador de IP permanece.

### F. Schema

Nenhuma migration. V1–V46 intactas. Sem tabela de auditoria.

### G. Contrato do login (#99)

Esta branch não altera o 200 do login, `AuthController` nem `LoginResponse`. A #99 decide corpo versus `X-User-Token`.

### H. JWT já emitido depois do reset

Sem revogação e sem logout. Token antigo vale até o TTL de 1 h.

### I. Flag esquecida em `true`

Reset idempotente quando email e senha já conferem. Documentar: depois do login 200, desligar `ADMIN_PASSWORD_RESET` e reiniciar.

### J. `render.yaml`

Declarar `JWT_HMAC_SECRET`, `ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD` e `ADMIN_PASSWORD_RESET` com `sync: false`. Nenhum valor no repositório.

## Fora de escopo

- Implementar neste passo de plano; `/speckit.tasks`; `/speckit.implement`.
- Contrato do token no login (#99), ordem 401/422 (#88), status do dedup (#89).
- Reset de senha de curador ou usuário comum; “esqueci minha senha”; OTP; login social.
- Refresh, logout, revogação de JWT, CAPTCHA.
- Abrir PR, merge, comentário em issue.
- Coluna `is_admin`, tabela `admin`, seed de curadores.

## Próximo passo

Revisão humana do plano. `specs/83-admin-login/checks.md` já deriva C1–C14 para `/speckit.verify`. Implementação numa sessão seguinte, em janela nova. Sem PR nesta sessão.
