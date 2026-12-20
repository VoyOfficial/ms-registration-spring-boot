# Contract: Signup público

`POST /api/registration/v1/users`

Continua sendo o cadastro. Passa a exigir só os campos de login. Não cria sessão.

## Request

Obrigatórios: `email`, `password`.

Opcionais, quando enviados, mantêm as regras atuais de tamanho e enum: `name`, `surname`, `phone`, `dateBirth`, `sex`, `maritalStatus`, `city`, `state`, `cpf`, `occupation`.

Proibidos: `role`, `roles`. Qualquer valor presente é 422.

## Responses

| Status | Quando |
| --- | --- |
| 201 | Usuário criado. `Location: /v1/users/{id}`. Corpo vazio. Papel gravado: só USER. Senha só como bcrypt. |
| 409 | Email já existe. Mensagem sem o email. |
| 422 | Corpo inválido, inclusive papel enviado pelo cliente. |

Email, senha, CPF e telefone não aparecem em log nem na mensagem de erro.
