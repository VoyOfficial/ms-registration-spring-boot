# Research: Login (issue #72)

## Decision: Credencial na tabela `registration."user"`

- **Decision**: Colunas `email` (única, gravada em minúsculas) e `password_hash`. As colunas NOT NULL atuais do perfil (nome, sobrenome, telefone, nascimento, sexo, estado civil, cidade, UF, CPF, profissão) passam a aceitar nulo.
- **Rationale**: L1/L2 e o resumo do pedido. O signup exige só email e senha.
- **Alternatives considered**: Tabela de credenciais separada; CPF como login; login social. Rejeitadas nas decisões.

## Decision: JWT em `X-User-Token`

- **Decision**: O filtro de usuário lê só `X-User-Token`. `Authorization: Bearer` fica no `ApiAccessTokenFilter`. A ordem do filtro de usuário é depois do filtro da API (`HIGHEST_PRECEDENCE + 30`).
- **Rationale**: L3. Com `REQUIRE_API_TOKEN=true` os dois cabeçalhos viajam juntos. Um único `Authorization` não cabe os dois valores.
- **Alternatives considered**: Bearer com prefixo diferente no mesmo cabeçalho. Rejeitado porque a requisição só tem um `Authorization`.

## Decision: HMAC-SHA256, 1 hora, claims fixos

- **Decision**: `iss=voy-ms-registration`, `aud=voy-app`, `userId`, `iat`, `exp`. TTL em `voy.security.jwt.ttl` (default `1h`). O decoder exige `exp`, `iss` e `aud`. Sem refresh e sem logout.
- **Rationale**: L4 e L5. Rotação de chave fica fora (token de 1 hora).
- **Alternatives considered**: Assinatura assimétrica; papel dentro do token. Rejeitados.

## Decision: Papéis normalizados e curador em duas tabelas

- **Decision**: `registration.role` com linhas ADMIN, CURATOR, USER (não é enum do Postgres) e `registration.user_role`. `registration.curator.active` é o estado. A rota de curadoria exige os dois. O Java espelha os nomes num enum.
- **Rationale**: L6 e a decisão de fonte de verdade. Desativar curador é imediato porque a leitura é no banco.
- **Alternatives considered**: Coluna `is_admin`; tabela `admin`; papel no token. Rejeitados.

## Decision: Bootstrap do admin e endpoint de curador

- **Decision**: A migration só insere os três papéis. `AdminBootstrap` cria o admin se `ADMIN_EMAIL` e `ADMIN_INITIAL_PASSWORD` existem, não duplica e não faz nada se faltam. `POST /v1/admin/curators` cria usuário + CURATOR + curador ativo numa transação. Signup público só grava USER e responde 422 se o cliente manda `role` ou `roles`.
- **Rationale**: Decisões de criação do admin, de curadores e do contrato do endpoint. L8 descarta a V31.
- **Alternatives considered**: Senha na migration; curadores pelo signup público; endpoints `/v1/admin/admins` e `/v1/admin/users` agora. Fora de escopo.

## Decision: bcrypt 12 e falha na subida

- **Decision**: `BCryptPasswordEncoder(12)` atrás da porta `PasswordHasher`. `JwtHmacSecretEnvironmentPostProcessor` aborta se `voy.security.jwt.hmac-secret` está vazio ou tem menos de 32 bytes. O yaml de teste define um segredo válido. Nenhum segredo real entra no repositório.
- **Rationale**: L11. O default vazio atual faz o filtro ignorar todo token.
- **Alternatives considered**: Argon2; falhar só na primeira requisição. Rejeitados.

## Decision: 401 idêntico e 422 só nas rotas novas e no signup

- **Decision**: Login inválido usa uma única exceção e a mesma mensagem i18n. Validação de login, signup e criação de curador devolve 422. O handler global continua 400 nas outras rotas, para não quebrar a suíte.
- **Rationale**: L9. O projeto já usa 422 em alguns fluxos e 400 no `UserController` atual.
- **Alternatives considered**: Mudar todo `MethodArgumentNotValidException` para 422. Quebraria testes que fixam 400.

## Decision: Postgres de verdade só na IT de aceite

- **Decision**: `*IT.java` no Failsafe aplicam o Flyway num Postgres real. Os testes atuais permanecem em H2 com `ddl-auto=update` e Flyway off. Sem Docker neste ambiente, a IT usa o Postgres local (`voy_login_it` / `voy_login_noadmin`) em vez de Testcontainers. `IT_DATASOURCE_URL`, `IT_DATASOURCE_NO_ADMIN_URL`, `IT_DATASOURCE_USERNAME` e `IT_DATASOURCE_PASSWORD` são obrigatórias. Sem elas a IT falha com mensagem clara. Não há default no código nem em `it-datasource.properties`.
- **Rationale**: L13. Repositório em memória não pega o schema.
- **Alternatives considered**: Apontar a suíte inteira para Postgres. Desnecessário e lento para o pre-commit.

## Decision: JDBC para role, user_role, curator e place_curation

- **Decision**: `RelationalRoleRepository`, `RelationalCuratorRepository` e `RelationalCuratedPlaceRepository` usam `JdbcTemplate`. Não há `RoleModel`, `UserRoleModel`, `CuratorModel` nem `PlaceCurationModel`. `User` e `Place` continuam em JPA.
- **Rationale**: Essas tabelas só precisam de insert, exists e count. Um adapter JDBC evita quatro entidades JPA e o mapeamento de PK composta em `user_role`. O place da curadoria mínima ainda passa por `PlaceJpaRepository`, que já existe.
- **Alternatives considered**: Model JPA para cada tabela nova. Mais código para o mesmo SQL.

## Decision: Testes de controller com `@SpringBootTest`

- **Decision**: `AuthControllerTest`, `AdminCuratorControllerTest` e `CuratorPlaceControllerTest` usam `@SpringBootTest` + `MockMvc`, como o restante dos testes de controller deste repositório.
- **Rationale**: `@WebMvcTest` não sobe o contexto completo. Sem JPA, `RelationalUserRepository` falha por falta de `UserJpaRepository`. Incluir a config de segurança não resolve isso de forma trivial.
- **Alternatives considered**: `@WebMvcTest` com mocks de todos os repositórios JPA. Mais setup do que o padrão já usado em `UserControllerTest` e `PlaceControllerTest`.

## Decision: Curadoria mínima

- **Decision**: `POST /v1/curators/places` autentica, exige CURATOR ativo, grava um place com os campos ainda obrigatórios e uma linha em `place_curation`, e devolve 201. Não replica provenance, dedup nem o seed da #67.
- **Rationale**: O teste 5 pede 201/403/401 nessa rota e ela não existe em `develop`.
- **Alternatives considered**: Copiar a branch `plan/67-v2-nearby-places`. Inclui a V31 que a L8 manda descartar e altera uma branch proibida.
