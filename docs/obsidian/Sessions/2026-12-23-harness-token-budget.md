---
type: session
date: 2026-12-23
workitems: []
tags: [session, workflow, harness, tokens]
status: closed
parent_workitem: none
parent_session: none
---

# Session: Harness token budget

## Work Item

- Nenhum. Atualizacao de workflow a partir do playbook de token budget do projeto irmao.

## Contexto

O agente pagava playbook, graphify e Spec Kit em todo turno. O glob de Java ainda anexava arquitetura e SOLID.

## O que foi feito

- Always-on ficou so `harness-engineering.mdc` mais o ponteiro `AGENTS.md` (2287 bytes).
- Playbook e convencoes carregam no glob `src/**/*.java`. Arquitetura e SOLID sairam do glob.
- Startup nao le sessao, grafo nem glossario. Feedforward pede Work Item, sessao mais recente e recorte.
- Hooks curtos: sessionStart, guarda de commit/push, guarda de git destrutivo, verify e session save.
- `CURRENT_WORK.md` ficou abaixo de 2500 bytes, sem URL.
- Rules longas de arquitetura, SOLID, piramide e documentacao foram reescritas sem tirar a politica.
- `docs/obsidian/` e `specs/` continuam commitados.

## Decisoes tecnicas

- [[Decisions/012-harness-token-budget]]

## Arquivos modificados

- `.cursor/rules/harness-engineering.mdc`, `ms-registration.mdc`, `architecture.mdc`, `solid-principles.mdc`
- `.cursor/hooks.json` e `.cursor/hooks/`
- `specs/harness-token-budget/prove.py`, `specs/harness-token-budget-r2/prove.py`
- `docs/obsidian/CURRENT_WORK.md`

## Review

- Guardas de commit leem flags, nao o texto da mensagem. `commit -n` e `-nm` tambem bloqueiam.
- Matchers aceitam opcoes globais do git (`-C`, `-c`, `--no-pager`).
- `git clean` com `-f` em qualquer forma e destrutivo quando ha skip-worktree.
- Session save compara o snapshot do startup. Turno so de leitura fica em silencio. Commit posterior nao esconde spec sem sessao.
- O parser trata newline, `$(...)`, `bash -c` e `git -C`. `-uno` e `-S` com id nao sao lidos como `-n`.
- Snapshot fica por `conversation_id`. Edicao extra em arquivo ja sujo muda o fingerprint. Merge lista arquivos contra o primeiro pai. Commit com sessao nao pede save de novo.
- Newline dentro de aspas nao corta o commit. `$(...)` respeita aspas e o guard tambem le o comando de dentro. `eval` com varios argumentos usa os tokens ja separados.
- Save de sessao conta so no first-parent, e merge nao conta como save. `CURRENT_WORK.md` vindo de `develop` nao esconde spec sem sessao. Fix em `0c46415`.
- Snapshot em `/tmp/ms-registration-harness` fica com diretorio `0700` e arquivo `0600`. Outra conta local nao le status nem nome de arquivo untracked. Fix em `655da1e`.
- Aspas escapadas nao escondem `$(...)`. `eval` com argumento citado e outro argumento ainda ve `git commit --no-verify`. Fix em `b2e6234`.
- Startup nao cai no Windows se `os.getuid` faltar. Substituicao em posicao de flag, `core.hooksPath` e `python3 -c` nao pulam o guard. Fix em `52e60df`.
- Cauda do playbook lida: sem Kiro, sem `verification.md` do autor. Formato de commit e convencoes deixam de apontar para `AGENTS.md` e `docs/memory/`, que nao guardam essa politica.
- Guard de commit le `core.hooksPath` nas opcoes do git, nao no texto da mensagem. Substituicao colada em `-m` ou `--message=` nao e tratada como bypass. Matcher aceita `python3 -u -c` e global fora da lista curta. Snapshot abre o diretorio com `O_NOFOLLOW`.
- `-SUBST` e `-qSUBST` nao passam como valor de opcao. Alias ignora maiuscula e alias de shell com `!` e reparseado. Override de hooks no ambiente atravessa `bash -c`. Reset trata `SUBST` depois de `-q` ou da revisao como possivel `--hard`.
- `-S`, `-u`, `--gpg-sign` e `--untracked-files` so levam valor colado. Um `-n` ou `--no-verify` depois deles continua sendo lido como pulo de hook.
- Substituicao depois de `--gpg-sign=` ou `--untracked-files=` e o valor da opcao, nao um pulo de hook. `--no-verify` depois desse valor continua negado.

## Proximos passos

- Verify independente numa sessao que nao implementou este harness.
