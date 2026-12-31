---
type: session
date: 2026-12-31
workitems: [ISSUE-93]
tags: [session, bugfix, place, recommendations, lean-checks]
status: in-progress
parent_workitem: [[ISSUE-93]]
parent_session: [[2026-12-31-issue-93-recommendations-radius-lean-plan]]
---

# Session: Issue 93 — lean-checks do plano do raio das recomendações

## Objetivo

Rodar `/speckit.lean-checks` numa sessão nova sobre `fix/93-recommendations-radius` em `4b17e1f`. Conferir o plano da #93, fechar gaps reais em `plan.md` e `checks.md`. Sem código de produção, sem pull request.

## Completado

- [x] Plano e checks lidos no HEAD da branch; issue #93 e irmãs #87 e #90 conferidas
- [x] Causa atual confirmada: expansão de 5 em 5 km até `LIMIT_MAX_BOUNDING_BOX`; no Render o teto é 100
- [x] Distâncias haversine: Porto Alegre → seeds V21 ficam a 79,3–84,5 km; Gramado `-29.37855,-50.8744` → os 11 seeds ficam a ≤ 4,4 km
- [x] Gaps reais fechados em `specs/93-recommendations-radius/plan.md` e `checks.md`
- [x] Nenhum arquivo em `src/` alterado

## Gaps fechados no plano

- C1 e C3 passariam verdes no bug atual se o IT usasse o teto de teste 50: Gramado está a ~79 km, e a expansão para em 50. Os casos Porto Alegre agora exigem `limitMaxBoundingBox=100`
- A prova HTTP podia cair no H2 de `src/test/resources/application.yaml`; agora exige `NearbyV2PostgresSupport.register` e `recreateAndMigrate`
- `RecommendedPlacesTestData.seed()` apaga o banco e troca os nomes do V21; o IT da #93 mantém os seeds Flyway
- C4 e C7 não podem fechar no H2 de `RecommendedPlacesIntegrationTest`
- C10 apontava só `ApiDocumentationValidatorTest`, que não lê o texto de `range`; agora `OpenApiDocsSmokeTest` afirma o teto duro
- Overlap com #87 e #90: o último a integrar em `develop` rebaseia; C13 lê o contrato HTTP vigente; C14 impede desfazer a validação da #87 ou a leitura sem foto da #90

## Arquivos

| Arquivo | Mudança |
| --- | --- |
| `specs/93-recommendations-radius/plan.md` | Gaps de teto 100, Postgres, OpenAPI e rebase fechados |
| `specs/93-recommendations-radius/checks.md` | C1–C14 com provas mais estritas |
| `docs/obsidian/Sessions/2026-12-31-issue-93-recommendations-radius-lean-checks.md` | Sessão desta conferência |
| `docs/obsidian/Work Items/Bugs/ISSUE-93.md` | Link da sessão nova |
| `docs/obsidian/CURRENT_WORK.md` | #93 aponta para o lean-checks |

## Relacionado

- [[ISSUE-87]]
- [[ISSUE-90]]
- [[ISSUE-67]]
- [[Modules/place]]

## Próximo passo

Implementação numa sessão nova: ler o plano e `checks.md`, aplicar o Landing, provar C1–C14. Sem pull request.
