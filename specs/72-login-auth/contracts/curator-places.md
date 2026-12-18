# Contract: Curadoria mínima

`POST /api/registration/v1/curators/places`

Exige JWT em `X-User-Token`, papel CURATOR e linha `registration.curator.active=true`. Os dois são lidos do banco na chamada.

## Request

```json
{ "name": "Cafe do Largo", "latitude": -29.37, "longitude": -50.87 }
```

| Campo | Regra |
| --- | --- |
| `name` | Obrigatório, até 50 caracteres |
| `latitude` | Obrigatório |
| `longitude` | Obrigatório |
| `verdict` | Opcional. Se ausente, grava `LOCAL` |
| `note` | Opcional, até 500 caracteres |

## Effect

Grava um place (`name`, coordenadas, `address` porque a coluna segue NOT NULL) e uma linha em `place_curation`.

## Responses

| Status | Quando |
| --- | --- |
| 201 | Curador ativo. Corpo no formato `PlaceResponse` (id e name preenchidos). |
| 401 | Sem token ou token inválido, expirado, sem `exp`, assinatura ruim, `iss` ou `aud` errado. |
| 403 | Token válido de usuário comum ou de curador com `active=false`. |
| 422 | Corpo inválido. |

Fora deste contrato: listagem de curadorias, dedup, provenance e o seed de curadores da #67.
