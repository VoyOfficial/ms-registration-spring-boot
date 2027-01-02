# Current work

Snapshot curto para o startup. Uma linha por item. Sem URL.

## Active

- [[ISSUE-96]] — HEAD `5ef498ec` (merge 82/85/88). V47 conservadora em `adbe33c2`. Bugbot: finding médio não resolvido em paginação nearby. Próximo passo: revisão humana + `/speckit.verify` neste HEAD. Branch `fix/96-test-record`, PR #103. Session: [[2027-01-02-issue-96-merge-82-85-88]]. Sem merge.
- [[ISSUE-67]] — V2 nearby local-first on `plan/67-v2-nearby-places`. Independent lean-checks after the develop merge reconfirmed C1–C16 with no Criteria gap. Next step is `/speckit.verify` in a session that did not write this code. Session: [[2026-12-24-issue-67-lean-checks-after-develop-merge]].
- Harness token budget: always-on unico, glob de Java so playbook + convencoes, startup sem sessao/grafo. Branch `cursor/harness-token-budget-7cf4`.
- [[ISSUE-85]] — 400 fora da faixa em recommendations. Código em PR #103 via merge em `fix/96-test-record`. Session: [[2026-12-31-issue-85-latitude-validation-implement]].
- [[ISSUE-88]] — 401 antes da validação do corpo. Código em PR #103 via merge em `fix/96-test-record`. Session: [[2026-12-31-issue-88-implement]].
- [[ISSUE-82]] — nearby local ranking implementado; landed em PR #103. Bugbot no HEAD aponta truncamento se o cursor sair do snapshot. Session: [[2026-12-31-issue-82-nearby-ranking-implement]].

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
