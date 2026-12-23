"""Parse git invocations out of a shell command for harness guards."""

from __future__ import annotations

import shlex

OPERATORS = {"&&", "||", ";", "|", "&", "(", ")", "\n"}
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


def mask_substitutions(command: str) -> str:
    out: list[str] = []
    index = 0
    quote = ""
    while index < len(command):
        char = command[index]
        if quote:
            out.append(char)
            if char == quote and (index == 0 or command[index - 1] != "\\"):
                quote = ""
            index += 1
            continue
        if char in {"'", '"'}:
            quote = char
            out.append(char)
            index += 1
            continue
        if char == "`":
            end = command.find("`", index + 1)
            out.append("SUBST")
            index = len(command) if end < 0 else end + 1
            continue
        if char == "$" and index + 1 < len(command) and command[index + 1] == "(":
            depth = 0
            cursor = index + 1
            while cursor < len(command):
                if command[cursor] == "(":
                    depth += 1
                elif command[cursor] == ")":
                    depth -= 1
                    if depth == 0:
                        cursor += 1
                        break
                cursor += 1
            out.append("SUBST")
            index = cursor
            continue
        out.append(char)
        index += 1
    return "".join(out)


def tokens(command: str) -> list[str]:
    lexer = shlex.shlex(mask_substitutions(command), posix=True, punctuation_chars=";&|()")
    lexer.whitespace_split = True
    lexer.whitespace = " \t\r"
    try:
        parts = list(lexer)
    except ValueError:
        parts = command.split()
    normalized: list[str] = []
    for part in parts:
        if "\n" in part and part not in OPERATORS:
            chunks = part.split("\n")
            for offset, chunk in enumerate(chunks):
                if chunk:
                    normalized.append(chunk)
                if offset < len(chunks) - 1:
                    normalized.append("\n")
        else:
            normalized.append(part)
    return normalized


def invocations(command: str) -> list[tuple[str, list[str], str | None]]:
    parts = tokens(command)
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
            found.extend(invocations(" ".join(parts[index + 1 :])))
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
