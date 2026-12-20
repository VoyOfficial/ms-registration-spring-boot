# Data Model: Login (issue #72)

## User (`registration."user"`)

Campos novos:

| Campo | Tipo | Regra |
| --- | --- | --- |
| `email` | `varchar(255)` | Único em minúsculas. Nulo só para linha antiga sem credencial. |
| `password_hash` | `varchar(255)` | bcrypt custo 12. Nunca a senha pura. Nulo se não há credencial. |

Campos que deixam de ser `NOT NULL`: `name`, `surname`, `phone`, `date_birth`, `sex`, `marital_status`, `city`, `state`, `cpf`, `occupation`.

`cpf` continua único. Vários nulos são permitidos no Postgres. O validador de CPF ignorado trata nulo como válido, para o segundo signup sem CPF não colidir com `findByCpf(null)`.

Validação de entrada:

- Signup: `email` obrigatório e bem formado; `password` obrigatório; `role` e `roles` proibidos (422).
- Login: `email` e `password` obrigatórios; email bem formado.
- Curador: `name` (1–30), `email`, `password` obrigatórios.

Estado: login não cria linha. Signup cria a linha e o papel USER. Sem `password_hash`, o login responde 401 genérico.

## Role (`registration.role`)

| Campo | Tipo | Regra |
| --- | --- | --- |
| `id` | `bigserial` | PK |
| `name` | `varchar(32)` | Único. Linhas `ADMIN`, `CURATOR`, `USER`. Não é enum do Postgres. |

A migration insere as três linhas. Não insere usuário, senha nem hash.

## UserRole (`registration.user_role`)

| Campo | Tipo | Regra |
| --- | --- | --- |
| `user_id` | `bigint` | FK para `"user"`. Parte da PK. |
| `role_id` | `bigint` | FK para `role`. Parte da PK. |

Leitura em toda chamada protegida. O token não carrega papel.

Transições:

- Signup → só USER.
- Bootstrap → só ADMIN, se ainda não existe admin com aquele email e se não existe outro admin.
- Criar curador → só CURATOR no usuário novo.
- A exceção “admin também curador” cabe no modelo (duas linhas). Nenhum endpoint desta issue faz essa segunda atribuição.

## Curator (`registration.curator`)

| Campo | Tipo | Regra |
| --- | --- | --- |
| `id` | `bigserial` | PK |
| `user_id` | `bigint` | Único, FK para `"user"` |
| `active` | `boolean` | Default true. `false` bloqueia curadoria e não bloqueia login. |
| `created_at` | `timestamp` | Default `now()` |

## PlaceCuration (`registration.place_curation`)

| Campo | Tipo | Regra |
| --- | --- | --- |
| `id` | `bigserial` | PK |
| `place_id` | `bigint` | FK para `place` |
| `curator_id` | `bigint` | FK para `curator` |
| `verdict` | `varchar(32)` | Obrigatório na linha. Default de aplicação `LOCAL` se o cliente omitir. |
| `note` | `varchar(500)` | Opcional |
| `created_at` | `timestamp` | Default `now()` |

Único em (`place_id`, `curator_id`).

O place gravado pela rota mínima preenche `name`, `latitude`, `longitude` e `address` (a coluna `address` segue `NOT NULL` na V7).

## Token

Não é persistido.

| Claim | Valor |
| --- | --- |
| `userId` | id numérico do usuário |
| `iat` | emissão |
| `exp` | emissão + TTL (default 1 hora). Ausência recusa o token. |
| `iss` | `voy-ms-registration` |
| `aud` | `voy-app` |

Fora do token: email, senha, CPF, telefone, papel.
