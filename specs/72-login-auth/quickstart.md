# Quickstart: validar o login

Pré-requisito: PostgreSQL 16 em `127.0.0.1:5432`, bancos `voy_login_it` e `voy_login_noadmin`. As ITs de Postgres **não** têm default de URL, usuário ou senha. Exporte:

```bash
export IT_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5432/voy_login_it
export IT_DATASOURCE_NO_ADMIN_URL=jdbc:postgresql://127.0.0.1:5432/voy_login_noadmin
export IT_DATASOURCE_USERNAME=postgres
export IT_DATASOURCE_PASSWORD=password
```

Sem essas variáveis, `LoginAuthIT`, `LoginAuthApiTokenIT`, `AdminBootstrapIT`, `AdminBootstrapMissingEnvIT` e `LoginMainConfigIT` falham com uma mensagem pedindo `IT_DATASOURCE_*`. `./mvnw clean verify` e o hook de pre-push usam o mesmo contrato: com as variáveis definidas, o gate completo roda. Este ambiente não tem Docker, então a IT não usa Testcontainers; ela aplica o Flyway nesse Postgres real. O repositório não tem workflow de CI em `.github/workflows/`, então esses testes não rodam numa pipeline.

Segredo de teste (já no yaml de teste, 32 bytes): `voy-jwt-hmac-secret-test-32bytes`.

## Suíte de aceite

```bash
./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT,LoginAuthApiTokenIT,AdminBootstrapIT,LoginMainConfigIT,JwtHmacSecretStartupTest
```

`JwtHmacSecretStartupTest` roda no Surefire (não é `*IT`).

`LoginMainConfigIT` sobe a aplicação com `src/main/resources/application.yaml` (não o YAML de teste) e faz signup, login e `GET /v1/users/{id}`.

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
| `LoginMainConfigIT` | YAML principal: schema `registration`, signup, login e GET autenticado |
| `JwtHmacSecretStartupTest` | Sobe falha com segredo vazio ou curto |

Detalhe dos corpos: [contracts/](contracts/).
