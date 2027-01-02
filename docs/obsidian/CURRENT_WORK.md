# Current work

Snapshot curto para o startup. Uma linha por item. Sem URL.

## Active

- [[ISSUE-86]] — token de paginação inválido em recomendações e busca. Branch `fix/86-invalid-page-token` em `8c8740c`. Implementado; `./mvnw clean verify` verde. Session: [[2026-12-31-issue-86-invalid-page-token-implement]]. Sem pull request. Próximo: `/speckit.verify` numa sessão que não implementou o código.
- [[ISSUE-67]] — V2 nearby local-first on `plan/67-v2-nearby-places`. Independent lean-checks after the develop merge reconfirmed C1–C16 with no Criteria gap. Next step is `/speckit.verify` in a session that did not write this code. Session: [[2026-12-24-issue-67-lean-checks-after-develop-merge]].
- Harness token budget: always-on unico, glob de Java so playbook + convencoes, startup sem sessao/grafo. Branch `cursor/harness-token-budget-7cf4`.
- [[ISSUE-96]] — verify de `91eee7ee` FAIL em C13–C15; `adbe33c2` alinhou checks e plano à regra conservadora. Próximo passo: `/speckit.verify` no HEAD atual. Branch `fix/96-test-record`, PR #103. Session: [[2027-01-01-issue-96-verify-r7]]. Sem merge.
- [[ISSUE-85]] — latitude/longitude fora da faixa em `GET /v1/places/recommendations` deve devolver 400. Branch `fix/85-latitude-validation`. Implementado; `./mvnw clean verify` verde. Próximo passo: `/speckit.verify` numa sessão que não escreveu este código. Session: [[2026-12-31-issue-85-latitude-validation-implement]]. Sem pull request.
- [[ISSUE-88]] — autenticar antes de validar o corpo nas rotas de admin e curador. Branch `fix/88-auth-before-validation`. Landing implementado; `./mvnw clean verify` verde. Session: [[2026-12-31-issue-88-implement]].
- [[ISSUE-82]] — nearby usa o ranking local-first. Branch `fix/82-nearby-ranking`. Session: [[2026-12-31-issue-82-nearby-ranking-lean-checks]].

## Blocked

- none

## Recently Completed

- [[ISSUE-75]] — política de senha forte no cadastro, na criação de curador e no bootstrap do admin. Merged into `develop` via PR #79 (`6fcf079`). Session: [[2026-12-25-issue-75-lean-checks-after-develop-merge]].
- [[ISSUE-73]] — limite de tentativas de login e teto de cadastro por IP. Merged into `develop` via PR #78. Session: [[2026-12-24-issue-73-login-rate-limit-fix-r2]].
- [[ISSUE-72]] — login por email e senha, JWT em `X-User-Token`, papéis e curadores. Merged into `develop` via PR #74. Sessions: [[2026-12-17-issue-72-login-auth]], [[2026-12-20-issue-72-lean-checks]].
- [[ISSUE-68]] — Cursor de `GET /v1/places` amarrado à busca, com expiração e 400 para token inválido. Session: [[2026-12-10-issue-68-nearby-pagination-token]].
- [[ISSUE-66]] — paginação `nextPageToken` (alias `nextTokenPage`), `isSaved` explícito sem login, e V22 estendendo só o seed V21 cujo fim ainda é início mais um ano. Session: [[2026-12-10-issue-66-nearby-listing-bugs]]. Decision: [[Decisions/011-nearby-listing-bugs]].
- API access token em `/v1/**` (`REQUIRE_API_TOKEN` + `API_ACCESS_TOKEN`). Session: [[2026-11-17-api-access-token]].
- Search by name stays inside 5 km of the given coordinates, including `Mais avaliados`. Session: [[2026-11-15-place-search-radius]].
- Live Google IT + DoD Places (PR #63): gate com Google real e teto de foto tambem no path de search. Session: [[2026-11-14-places-live-it-dod]].
- Foto da lista usa um teto so: 150KB armazenados, 200 mil caracteres em base64. Session: [[2026-11-14-list-photo-size-limit]].
- Lista nearby em Gramado quebrava e a busca de pizza levava cerca de 2 minutos. Session: [[2026-11-14-nearby-list-and-search-speed]].
- Busca de places deixava o POST preso baixando a galeria inteira. Session: [[2026-11-14-place-search-hang]].
- [[ISSUE-59]] — Banner base64 no carrossel e lista sem a galeria. Sessions: [[2026-11-14-issue-59-place-banner-and-search-filter]], [[2026-11-14-issue-59-slim-place-list]].
- [[ISSUE-54]] — Busca de locais. PR #56 merged into `develop`. Optional `/speckit.verify` in a non-author session and closing GitHub issue #54 remain outside this work.
- [[ISSUE-50]] — Deploy remoto para integração mobile (tunnel + Render blueprint). Session: [[2026-10-26-issue-50-remote-instance]]. GitHub issue closed 2026-10-27.
- [[ISSUE-46]] — OpenAPI/Swagger for mobile + ApiDocumentationValidator (voy-app-react-native#80). PR #47 merged. Session: [[2026-10-19-issue-46-openapi-swagger-docs]]
- Workflow lean no harness (contexto always-on -67%, Spec Lean, gates jscpd/DoD, Reuse-First). Session: [[2026-10-19-workflow-lean-harness]]
- Workflow lean anterior: Spec Lean, TDD fora do loop, always-on reduzido.
- [[ISSUE-43]] — Sponsor table eligibility (`registration.sponsor`), PR #44. Session: [[2026-10-19-issue-43-sponsor-eligibility-table]]
- Merged PR #42 — sponsored place registry (issue #27)
- Merged PR #39 (`create-get-place-from-db` → `develop`) — nearby from DB, recommendations, review fixes
