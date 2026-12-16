---
type: session
date: 2026-12-13
workitems: [ISSUE-67]
tags: [session, place, nearby, v2, lean-checks]
status: open
parent_workitem: [[ISSUE-67]]
parent_session: none
---

# Session: Issue 67 — lean-checks nearby local-first

## Objetivo

Derivar `checks.md` do plano aceito e implementar o bloco V2 (migrations V23–V29, camadas hexagonais, testes). Sem Gate 2 E2E e sem `/speckit.verify` nesta sessão.

## Completado

- [x] `specs/67-v2-nearby-local-first/checks.md` (C1–C15)
- [x] Migrations V23–V29 (proveniência, vínculos, destino/quota, dedup, curador, LocalScore, seed gramado-canela)
- [x] Domain/application/infrastructure do discover, fallback, curadoria, dedup, seed e cobertura
- [x] `./mvnw clean test` — 326 testes, 0 falhas
- [x] Correção do verify independente (HEAD `c256317`): `is_local` preservado no re-ingest; dedup persiste na ingestão e no job; revalidação seleciona linhas Google expiradas e bloqueia destino nulo; discover deduplica por id; nota Tripadvisor só na resposta; `listMine` e seed de curadores; `coverage_verified_at` persistido; repositórios e `resolve` transacionais
- [x] `./mvnw clean test` — 338 testes, 0 falhas
- [x] Segundo verify: `address` NOT NULL no ingest e na curadoria; `destination_id` gravado e backfill V30; hotspot real no `LocalScoreRecomputeJob`; fallback não escapa erro de save; seed de recomendações antes do 404. Prova em `NearbyV2MigratedSchemaTest` (Flyway V1–V30 no Postgres)
- [x] Terceiro verify (itens com o Marlon): lote de dedup não despublica lugar já publicado e MERGE preserva `is_local`; fallback entra antes da ordenação; cobertura só carimba com OSM, FSQ OS e Cadastur; curadoria grava `place_source_link`
- [x] Quarto verify: `CurrentUserHelper` lê o claim JWT `userId` (id de `registration.user`) no SecurityContext. Sem autenticação ou sem o claim, continua null (401). Curador autenticado cria; usuário autenticado sem papel recebe 403
- [x] Lançamento com 4 curadores (101–104), não 8: o dono só pode contar com esses, inclusive ele. V31 semeia usuário + linha em `curator`. Nome da esposa (102), sobrenomes de Jonatas e Lázaro e demais campos pessoais são placeholder

## Próximo passo

`/speckit.verify` numa sessão que **não** implementou este código.

## Arquivos principais

- `specs/67-v2-nearby-local-first/checks.md`
- `src/main/resources/db/migration/V23__v2_place_provenance.sql` até `V29__seed_destination_quota_gramado_canela.sql`
- `src/main/java/br/voy/domain/service/DiscoverPlacesService.java`
- `src/main/java/br/voy/application/controller/PlaceController.java`
