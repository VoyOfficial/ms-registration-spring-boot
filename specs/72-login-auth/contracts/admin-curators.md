# Contract: Criar curador

`POST /api/registration/v1/admin/curators`

Exige JWT de um usuário com papel ADMIN em `X-User-Token`. O papel é lido do banco. Com `REQUIRE_API_TOKEN=true`, também exige o Bearer da API.

## Request

```json
{ "name": "Ada", "email": "ada@voy.test", "password": "initial-secret" }
```

Os três campos são obrigatórios. Nenhum papel vem no corpo. `name` tem no máximo 30 caracteres (coluna `user.name`).

## Effect

Numa transação: cria o usuário (senha bcrypt), atribui CURATOR e insere `registration.curator` com `active=true`.

## Responses

| Status | Quando | Corpo |
| --- | --- | --- |
| 201 | Criado | `{ "id": <userId> }` sem senha |
| 409 | Email já existe | `StandardError` sem o email |
| 422 | Corpo inválido | `StandardError` |
| 401 | Sem token ou token inválido/expirado | `StandardError` |
| 403 | Token válido sem papel ADMIN | `StandardError` |
