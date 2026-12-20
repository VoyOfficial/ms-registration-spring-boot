# Quickstart: validar o login

Pré-requisito: PostgreSQL 16 em `127.0.0.1:5432`, usuário `postgres`, bancos `voy_login_it` e `voy_login_noadmin`. A URL, o usuário e a senha vêm de `IT_DATASOURCE_URL`, `IT_DATASOURCE_USERNAME` e `IT_DATASOURCE_PASSWORD` (e `IT_DATASOURCE_NO_ADMIN_URL` para o banco sem admin). Os defaults locais ficam só nos placeholders de `src/test/resources/it-datasource.properties`. Este ambiente não tem Docker, então a IT não usa Testcontainers; ela aplica o Flyway nesse Postgres real. O repositório não tem workflow de CI em `.github/workflows/`, então esses testes não rodam numa pipeline.

Segredo de teste (já no yaml de teste, 32 bytes): `voy-jwt-hmac-secret-test-32bytes`.

## Suíte de aceite

```bash
./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT,LoginAuthApiTokenIT,AdminBootstrapIT,JwtHmacSecretStartupTest
```

`JwtHmacSecretStartupTest` roda no Surefire (não é `*IT`).

```bash
./mvnw test -Dtest=JwtHmacSecretStartupTest,LoginServiceTest,CreateCuratorServiceTest
```

## Gate completo

```bash
./mvnw clean verify
```

## O que cada classe prova

| Classe | Cenários da L13 |
| --- | --- |
| `LoginAuthIT` | 1–8 e 11, com `REQUIRE_API_TOKEN=false` |
| `LoginAuthApiTokenIT` | Os mesmos fluxos com `REQUIRE_API_TOKEN=true` e os dois cabeçalhos |
| `AdminBootstrapIT` | Bootstrap cria, é idempotente e não cria sem as variáveis |
| `JwtHmacSecretStartupTest` | Sobe falha com segredo vazio ou curto |

Detalhe dos corpos: [contracts/](contracts/).
