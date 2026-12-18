# Contract: Login

`POST /api/registration/v1/auth/login`

Público em relação ao JWT. Com `REQUIRE_API_TOKEN=true`, exige `Authorization: Bearer <API_ACCESS_TOKEN>`.

## Request

```json
{ "email": "ada@voy.test", "password": "correct horse" }
```

| Campo | Regra |
| --- | --- |
| `email` | Obrigatório, formato de email |
| `password` | Obrigatório, não vazio |

## Responses

| Status | Quando | Corpo |
| --- | --- | --- |
| 200 | Credencial válida | `{ "token": "<jwt>" }` |
| 401 | Email desconhecido, senha errada ou usuário sem hash | `StandardError` idêntico nos três casos. Mensagem `error.auth.invalid.credentials`. Sem email e sem senha. |
| 422 | Corpo inválido | `StandardError` de validação, status 422 |

O token não contém email, senha, CPF, telefone nem papel.
