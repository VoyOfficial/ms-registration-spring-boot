"""Parse git invocations out of a shell command for harness guards."""

from __future__ import annotations

import shlex

OPERATORS = {"&&", "||", ";", "|", "&", "(", ")"}
GLOBAL_WITH_VALUE = {
    "-C",
    "-c",
    "--git-dir",
    "--work-tree",
    "--namespace",
    "--config-env",
    "--exec-path",
    "--super-prefix",
}
COMMIT_WITH_VALUE = {
    "-m",
    "--message",
    "-F",
    "--file",
    "-C",
    "--reuse-message",
    "-c",
    "--reedit-message",
    "-t",
    "--template",
    "--author",
    "--date",
    "--cleanup",
    "--trailer",
    "--fixup",
    "--squash",
}
SHELLS = {"bash", "sh", "zsh", "dash"}


def _closing_paren(command: str, start: int) -> int:
    depth = 0
    quote = ""
    index = start
    while index < len(command):
        char = command[index]
        if char == "\\" and quote != "'" and index + 1 < len(command):
            index += 2
            continue
        if quote:
            if char == quote:
                quote = ""
            index += 1
            continue
        if char in {"'", '"'}:
            quote = char
        elif char == "(":
            depth += 1
        elif char == ")":
            depth -= 1
            if depth == 0:
                return index
        index += 1
    return len(command)


def split_statements(command: str) -> list[str]:
    statements: list[str] = []
    current: list[str] = []
    quote = ""
    index = 0
    while index < len(command):
        char = command[index]
        if char == "\\" and quote != "'" and index + 1 < len(command):
            current.append(char)
            current.append(command[index + 1])
            index += 2
            continue
        if quote:
            current.append(char)
            if char == quote:
                quote = ""
            index += 1
            continue
        if char in {"'", '"'}:
            quote = char
            current.append(char)
            index += 1
            continue
        if char == "\n":
            statements.append("".join(current))
            current = []
            index += 1
            continue
        current.append(char)
        index += 1
    statements.append("".join(current))
    return statements


def substitutions(command: str) -> list[str]:
    found: list[str] = []
    index = 0
    quote = ""
    while index < len(command):
        char = command[index]
        if char == "\\" and quote != "'" and index + 1 < len(command):
            index += 2
            continue
        if quote == "'":
            if char == "'":
                quote = ""
            index += 1
            continue
        if char == "'" and quote != '"':
            quote = "'"
            index += 1
            continue
        if char == '"' and quote != "'":
            quote = "" if quote == '"' else '"'
            index += 1
            continue
        if char == "`":
            end = command.find("`", index + 1)
            if end < 0:
                break
            found.append(command[index + 1 : end])
            index = end + 1
            continue
        if char == "$" and index + 1 < len(command) and command[index + 1] == "(":
            end = _closing_paren(command, index + 1)
            found.append(command[index + 2 : end])
            index = end + 1
            continue
        index += 1
    return found


def mask_substitutions(command: str) -> str:
    out: list[str] = []
    index = 0
    quote = ""
    while index < len(command):
        char = command[index]
        if char == "\\" and quote != "'" and index + 1 < len(command):
            out.append(char)
            out.append(command[index + 1])
            index += 2
            continue
        if quote == "'":
            out.append(char)
            if char == "'":
                quote = ""
            index += 1
            continue
        if char == "'" and quote != '"':
            quote = "'"
            out.append(char)
            index += 1
            continue
        if char == '"' and quote != "'":
            quote = "" if quote == '"' else '"'
            out.append(char)
            index += 1
            continue
        if char == "`":
            end = command.find("`", index + 1)
            out.append("SUBST")
            index = len(command) if end < 0 else end + 1
            continue
        if char == "$" and index + 1 < len(command) and command[index + 1] == "(":
            end = _closing_paren(command, index + 1)
            out.append("SUBST")
            index = min(len(command), end + 1)
            continue
        out.append(char)
        index += 1
    return "".join(out)


def tokens(command: str) -> list[str]:
    lexer = shlex.shlex(mask_substitutions(command), posix=True, punctuation_chars=";&|()")
    lexer.whitespace_split = True
    try:
        return list(lexer)
    except ValueError:
        return command.split()


def invocations(command: str) -> list[tuple[str, list[str], str | None]]:
    found: list[tuple[str, list[str], str | None]] = []
    for statement in split_statements(command):
        for inner in substitutions(statement):
            found.extend(invocations(inner))
        found.extend(invocations_from_tokens(tokens(statement)))
    return found


def invocations_from_tokens(parts: list[str]) -> list[tuple[str, list[str], str | None]]:
    found: list[tuple[str, list[str], str | None]] = []
    index = 0
    while index < len(parts):
        token = parts[index]
        base = token.rsplit("/", 1)[-1]
        if base in SHELLS and index + 2 < len(parts) and parts[index + 1] in {"-c", "-lc"}:
            found.extend(invocations(parts[index + 2]))
            index += 3
            continue
        if base == "eval" and index + 1 < len(parts):
            rest = parts[index + 1 :]
            for token in rest:
                if any(mark in token for mark in (" ", "\t", "\n", ";", "|", "&")):
                    found.extend(invocations(token))
            if len(rest) == 1:
                found.extend(invocations(rest[0]))
            else:
                found.extend(invocations_from_tokens(rest))
            break
        if token == "git" or token.endswith("/git"):
            subcommand, args, repo, index = _subcommand(parts, index + 1)
            if subcommand:
                found.append((subcommand, args, repo))
            continue
        index += 1
    return found


def _subcommand(parts: list[str], index: int) -> tuple[str | None, list[str], str | None, int]:
    repo = None
    while index < len(parts) and parts[index] not in OPERATORS:
        token = parts[index]
        if token in {"-C", "--work-tree", "--git-dir"} and index + 1 < len(parts):
            if token != "--git-dir":
                repo = parts[index + 1]
            index += 2
            continue
        if token.startswith("--work-tree="):
            repo = token.split("=", 1)[1]
            index += 1
            continue
        if token in GLOBAL_WITH_VALUE:
            index += 2
            continue
        if token.startswith("-"):
            index += 1
            continue
        args: list[str] = []
        cursor = index + 1
        while cursor < len(parts) and parts[cursor] not in OPERATORS:
            args.append(parts[cursor])
            cursor += 1
        return token, args, repo, cursor
    return None, [], repo, index


def commit_skips_hooks(args: list[str]) -> bool:
    index = 0
    while index < len(args):
        arg = args[index]
        if arg == "--":
            return False
        if arg in {"-n", "--no-verify"}:
            return True
        if arg in COMMIT_WITH_VALUE:
            index += 2
            continue
        if arg.startswith("--") and "=" in arg:
            index += 1
            continue
        if arg.startswith("-") and not arg.startswith("--"):
            cluster = arg[1:]
            consumed = False
            for offset, char in enumerate(cluster):
                if char in {"S", "u"}:
                    index += 1
                    consumed = True
                    break
                if char in {"m", "F", "C", "c", "t"}:
                    attached = cluster[offset + 1 :]
                    index += 1 if attached else 2
                    consumed = True
                    break
                if char == "n":
                    return True
            if not consumed:
                index += 1
            continue
        index += 1
    return False


def push_skips_hooks(args: list[str]) -> bool:
    return "--no-verify" in args


def clean_is_forced(args: list[str]) -> bool:
    for arg in args:
        if arg == "--":
            return False
        if arg in {"-f", "--force"}:
            return True
        if arg.startswith("-") and not arg.startswith("--") and "f" in arg[1:]:
            return True
    return False


def destructive(subcommand: str, args: list[str]) -> bool:
    if subcommand == "reset":
        return "--hard" in args
    if subcommand == "clean":
        return clean_is_forced(args)
    if subcommand == "stash" and args:
        return args[0] in {"drop", "pop", "clear"}
    return False
