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


def tokens(command: str) -> list[str]:
    lexer = shlex.shlex(command, posix=True, punctuation_chars=";&|()")
    lexer.whitespace_split = True
    try:
        return list(lexer)
    except ValueError:
        return command.split()


def invocations(command: str) -> list[tuple[str, list[str]]]:
    parts = tokens(command)
    found: list[tuple[str, list[str]]] = []
    index = 0
    while index < len(parts):
        token = parts[index]
        if token == "git" or token.endswith("/git"):
            subcommand, args, index = _subcommand(parts, index + 1)
            if subcommand:
                found.append((subcommand, args))
            continue
        index += 1
    return found


def _subcommand(parts: list[str], index: int) -> tuple[str | None, list[str], int]:
    while index < len(parts) and parts[index] not in OPERATORS:
        token = parts[index]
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
        return token, args, cursor
    return None, [], index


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
            for offset, char in enumerate(cluster):
                if char in {"m", "F", "C", "c", "t"}:
                    attached = cluster[offset + 1 :]
                    index += 1 if attached else 2
                    break
                if char == "n":
                    return True
            else:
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
