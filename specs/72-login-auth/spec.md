# Feature Specification: Login (admin, usuário, curador)

**Feature Branch**: `plan/72-login-auth`

**Created**: 2026-12-17

**Status**: Draft

**Input**: GitHub issue #72 and the comments titled "Decisão" (lacunas L1–L14). The summary in the implementation request is authoritative when it conflicts with an earlier comment.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Login com email e senha (Priority: P1)

Uma pessoa já cadastrada troca email e senha por um token de acesso de 1 hora.

**Why this priority**: Sem o token nenhum papel entra no lançamento.

**Independent Test**: `POST /v1/auth/login` com credencial válida devolve um JWT; senha errada e email desconhecido devolvem o mesmo 401.

**Acceptance Scenarios**:

1. **Given** um usuário com email e `password_hash` bcrypt, **When** o login recebe email e senha corretos, **Then** a resposta é 200 com um token cujos claims são `userId`, `exp`, `iat`, `iss=voy-ms-registration` e `aud=voy-app`.
2. **Given** email desconhecido, senha errada ou usuário sem credencial, **When** o login é chamado, **Then** os três casos devolvem o mesmo 401, com o mesmo corpo, sem revelar se a conta existe.
3. **Given** um corpo sem email, sem senha ou com email malformado, **When** o login é chamado, **Then** a resposta é 422.
4. **Given** um token expirado, com assinatura inválida, sem `exp`, ou com `iss`/`aud` errado, **When** ele é enviado em rota protegida, **Then** a resposta é 401.

---

### User Story 2 - Papéis lidos do banco (Priority: P1)

O token identifica o usuário. ADMIN, CURATOR e USER são lidos de `registration.user_role` em toda chamada.

**Why this priority**: Desativar um curador tem de valer na hora, sem esperar o token expirar.

**Independent Test**: O mesmo token de um curador ativo recebe 201 em `POST /v1/curators/places` e, depois de `curator.active=false`, recebe 403.

**Acceptance Scenarios**:

1. **Given** um curador com papel CURATOR e linha `curator.active=true`, **When** ele envia o token em `X-User-Token` para `POST /v1/curators/places`, **Then** a resposta é 201.
2. **Given** um usuário comum ou um curador desativado, **When** ele chama a mesma rota com token válido, **Then** a resposta é 403.
3. **Given** a mesma rota sem token, **When** ela é chamada, **Then** a resposta é 401.
4. **Given** `REQUIRE_API_TOKEN=true`, **When** as rotas acima são chamadas, **Then** `Authorization: Bearer` continua sendo só o `API_ACCESS_TOKEN` e o JWT continua em `X-User-Token`.

---

### User Story 3 - Cadastro público só cria USER (Priority: P1)

`POST /v1/users` cria um usuário comum com email e senha. Os outros campos do perfil passam a ser opcionais. O cliente não escolhe papel.

**Why this priority**: O lançamento implementa o signup, mas ele não pode promover ninguém.

**Independent Test**: Signup com email e senha grava só o papel USER; um corpo com `role` recebe 422 e não grava ADMIN nem CURATOR.

**Acceptance Scenarios**:

1. **Given** email e senha válidos e inéditos, **When** o signup é chamado, **Then** a resposta é 201, a senha fica em bcrypt custo 12 e o único papel é USER.
2. **Given** um corpo com `role` ou `roles`, **When** o signup é chamado, **Then** a resposta é 422 e nenhum papel privilegiado é gravado.
3. **Given** email já cadastrado, **When** o signup é chamado, **Then** a resposta é 409, sem a senha e sem o email no corpo do erro.

---

### User Story 4 - Admin de bootstrap e criação de curador (Priority: P1)

Na subida, se `ADMIN_EMAIL` e `ADMIN_INITIAL_PASSWORD` existem, o sistema cria um único admin. Esse admin cadastra curadores.

**Why this priority**: Não há senha em migration e os quatro curadores do lançamento entram por endpoint.

**Independent Test**: Com as variáveis, existe um admin; sem elas, não. `POST /v1/admin/curators` com o admin grava usuário, papel CURATOR e `curator.active=true` na mesma transação.

**Acceptance Scenarios**:

1. **Given** as duas variáveis, **When** a aplicação sobe, **Then** existe um usuário admin com senha bcrypt; subir de novo não duplica.
2. **Given** as variáveis ausentes, **When** a aplicação sobe, **Then** nenhum admin é criado.
3. **Given** um token ADMIN, **When** `POST /v1/admin/curators` recebe `name`, `email` e `password`, **Then** a resposta é 201 com o `id` e sem a senha.
4. **Given** token de USER ou CURATOR, **When** a mesma rota é chamada, **Then** a resposta é 403. Sem token, 401. Email duplicado, 409. Corpo inválido, 422.

---

### User Story 5 - Segredo JWT obrigatório (Priority: P1)

A aplicação não sobe se `JWT_HMAC_SECRET` está vazio ou tem menos de 32 bytes.

**Why this priority**: O comportamento atual (não autenticar ninguém em silêncio) deixa o serviço aberto sem aviso.

**Independent Test**: Subir com segredo ausente ou curto falha com erro claro. A suíte usa um segredo de teste válido.

**Acceptance Scenarios**:

1. **Given** `JWT_HMAC_SECRET` vazio ou com menos de 32 bytes, **When** a aplicação inicia, **Then** a inicialização falha com mensagem clara, sem imprimir o segredo.
2. **Given** um segredo de pelo menos 32 bytes, **When** a aplicação inicia, **Then** o filtro assina e valida com HMAC-SHA256.

---

### Edge Cases

- Usuário com email e sem `password_hash` recebe o mesmo 401 do login inválido.
- Curador desativado continua conseguindo login e recebe 403 só nas rotas de curadoria.
- Token sem `exp` é recusado mesmo que a assinatura seja válida.
- Email, senha, CPF e telefone não entram em log, mensagem de erro ou claim do token.
- O login nunca cria usuário.
- Não há refresh token, logout, rate limit, seed de curador nem endpoints `/v1/admin/admins` e `/v1/admin/users`.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Login é `POST /v1/auth/login` com `email` e `password`. Só autentica usuário existente.
- **FR-002**: O JWT vai em `X-User-Token`. `Authorization: Bearer` permanece exclusivo do `API_ACCESS_TOKEN`.
- **FR-003**: O token dura 1 hora (`voy.security.jwt.ttl`), com `userId`, `exp`, `iat`, `iss=voy-ms-registration`, `aud=voy-app`, assinado com HMAC-SHA256.
- **FR-004**: O filtro valida `exp`, `iss` e `aud` e recusa token sem `exp`.
- **FR-005**: Papéis são linhas em `registration.role` (ADMIN, CURATOR, USER) e `registration.user_role`. São lidos do banco a cada chamada e não vão no token.
- **FR-006**: Signup público (`POST /v1/users`) exige só email e senha, grava só USER e recusa papel vindo do cliente. CPF, telefone e os demais campos NOT NULL atuais ficam anuláveis.
- **FR-007**: O bootstrap cria o admin a partir de `ADMIN_EMAIL` e `ADMIN_INITIAL_PASSWORD`, com bcrypt, de forma idempotente, e não cria nada se as variáveis faltam. A migration só insere os papéis.
- **FR-008**: `POST /v1/admin/curators` exige ADMIN e, numa transação, cria o usuário, o papel CURATOR e `registration.curator` com `active=true`.
- **FR-009**: `POST /v1/curators/places` exige papel CURATOR e linha de curador ativa.
- **FR-010**: Senhas usam bcrypt custo 12 e nunca são logadas nem devolvidas.
- **FR-011**: `JWT_HMAC_SECRET` vazio ou menor que 32 bytes aborta a inicialização.
- **FR-012**: Não há rate limit, refresh, logout, seed V31, nem os endpoints futuros de admin/users.

### Key Entities

- **User**: ganha `email` (único, normalizado) e `password_hash`. Perfil antigo fica opcional.
- **Role / UserRole**: papéis normalizados, sem enum do Postgres.
- **Curator**: estado `active` do curador, separado do papel.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Os 11 cenários de teste da lacuna 13 passam contra Postgres com Flyway.
- **SC-002**: `./mvnw clean verify` passa.
- **SC-003**: Nenhum log de signup ou de repositório de usuário imprime email, senha, CPF ou telefone.
- **SC-004**: Migrations novas começam em V23 e não contêm senha nem hash.

## Assumptions

- A rota de login, não nomeada na issue, é `POST /v1/auth/login`. O contexto HTTP continua `/api/registration`.
- O signup público continua sendo `POST /v1/users`, alinhado ao cadastro novo: só email e senha são obrigatórios.
- `POST /v1/curators/places` não existe em `develop`. Esta issue entrega a rota com a regra de acesso pedida e persiste um place mínimo mais `place_curation`. Não traz o restante da #67.
- A V31 da branch `plan/67-v2-nearby-places` não é recriada. As migrations V23+ desta issue usam os próximos números livres em `develop` (V22 é a última). Isso colide de número com a branch da #67, que ainda não foi mergeada; a branch da #67 não é alterada.
- Um usuário tem um papel, com a exceção de o admin também poder ser curador. O bootstrap só atribui ADMIN. O endpoint de curador cria um usuário novo já como CURATOR, não promove o admin.
