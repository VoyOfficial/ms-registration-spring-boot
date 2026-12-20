# Checks — Login (admin, usuário, curador)

## Coverage

Um item por critério. O `plan.md` não tem seção Criteria; os itens abaixo são os Success Criteria da spec apontada pelo plano, com SC-001 aberto nos 11 cenários da L13.

- [x] C1: Login válido devolve token HMAC-SHA256 com `userId`, `exp`, `iat`, `iss=voy-ms-registration`, `aud=voy-app` e validade de 1 hora.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#validLoginReturnsTokenWithClaims`

- [x] C2: Senha errada, email desconhecido e usuário sem hash devolvem o mesmo 401, com corpo idêntico, e o login não cria usuário.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#wrongPasswordAndUnknownEmailReturnIdentical401`

- [x] C3: Corpo inválido no login e no signup devolve 422.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#invalidLoginAndSignupBodiesReturn422`

- [x] C4: Token expirado, com assinatura inválida, sem `exp` ou com `iss`/`aud` errado devolve 401.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#rejectedTokensReturn401`

- [x] C5: `X-User-Token` em `POST /v1/curators/places` devolve 201 para curador ativo, 403 para usuário comum e para curador desativado, e 401 sem token.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#curatorPlaceAccessFollowsRoleAndActiveFlag`

- [x] C6: Criar curador devolve 201 para admin e 403 para quem não é admin, e grava usuário, papel CURATOR e curador ativo na mesma transação.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#adminCreatesCuratorAtomically`

- [x] C7: Signup público não aceita papel vindo do cliente e grava só USER.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#publicSignupCannotSetRole`

- [x] C8: Bootstrap cria o admin, não duplica e não cria nada sem as variáveis.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=AdminBootstrapIT,AdminBootstrapMissingEnvIT`

- [x] C9: A aplicação não sobe com `JWT_HMAC_SECRET` vazio ou menor que 32 bytes.
  - Prova: `./mvnw test -Dtest=JwtHmacSecretStartupTest`

- [x] C10: Os fluxos acima também passam com `REQUIRE_API_TOKEN=true` e os dois cabeçalhos.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthApiTokenIT`

- [x] C11: Senhas ficam gravadas com bcrypt custo 12.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#passwordsAreStoredAsBcrypt`

- [x] C12: Email, senha, CPF e telefone não aparecem em log de signup ou de repositório de usuário, nem no erro, nem no token.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#personalDataStaysOutOfLogsErrorsAndToken`

- [x] C13: Migrations novas começam em V23 (V23–V25) e não contêm senha nem hash.
  - Prova: `./mvnw -DskipITs=false failsafe:integration-test failsafe:verify -Dit.test=LoginAuthIT#migrationsStartAtV23WithoutSecrets`

## Handoff

- Plano: specs/72-login-auth/plan.md
- Landing: migrations V23–V25, login, signup, bootstrap do admin, `POST /v1/admin/curators`, `POST /v1/curators/places`, filtro `X-User-Token`, falha de startup do segredo, ITs de Postgres
- Fora de escopo: refresh, logout, rate limit (#73), seed V31, `POST /v1/admin/admins`, `POST /v1/admin/users`, branch `plan/67-v2-nearby-places`
- Verificador: `/speckit.verify` numa sessão que não implementou este código
