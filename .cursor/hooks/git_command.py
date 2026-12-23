"""Parse git invocations out of a shell command for harness guards."""

from __future__ import annotations

import re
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
    "--attr-source",
    "--shallow-file",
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
COMMIT_ATTACHED_VALUE = {
    "--gpg-sign",
    "--untracked-files",
}
SHELLS = {"bash", "sh", "zsh", "dash"}
INTERPRETERS = {"python", "python3", "py"}
SCRIPT_INTERPRETERS = {"perl", "ruby", "node", "php"}
COMMIT_SHORT_VALUES = set("mFCctSu")
PUSH_SHORT_VALUES = {"o"}
RESET_MODES = {"--soft", "--mixed", "--hard", "--merge", "--keep"}
PUSH_WITH_VALUE = {
    "--repo",
    "--receive-pack",
    "--exec",
    "--push-option",
    "-o",
}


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


def invocations(command: str, inherited_override: bool = False) -> list[tuple[str, list[str], str | None, bool]]:
    found: list[tuple[str, list[str], str | None, bool]] = []
    for statement in split_statements(command):
        for inner in substitutions(statement):
            found.extend(invocations(inner, inherited_override))
        found.extend(invocations_from_tokens(tokens(statement), inherited_override))
        found.extend(piped_shell_commands(statement))
    return found


def mark_override(
    found: list[tuple[str, list[str], str | None, bool]], override: bool
) -> list[tuple[str, list[str], str | None, bool]]:
    if not override:
        return found
    return [
        (subcommand, args, repo, flag or subcommand in {"commit", "push"})
        for subcommand, args, repo, flag in found
    ]


def piped_shell_commands(statement: str) -> list[tuple[str, list[str], str | None, bool]]:
    if not re.search(r"\|\s*(?:/(?:usr/)?bin/)?(?:bash|sh|zsh|dash)\b", statement):
        return []
    found: list[tuple[str, list[str], str | None, bool]] = []
    for single, double in re.findall(r"'([^']*)'|\"([^\"]*)\"", statement):
        found.extend(invocations(single or double))
    return found


def env_overrides_hooks(token: str) -> bool:
    if "=" not in token:
        return False
    key, value = token.split("=", 1)
    lowered = key.lower()
    if lowered == "git_config_parameters":
        return value == "SUBST" or value.startswith("$") or "core.hookspath" in value.lower()
    if re.fullmatch(r"git_config_key_\d+", lowered):
        return value.lower() == "core.hookspath" or value == "SUBST" or value.startswith("$")
    return False


def invocations_from_tokens(
    parts: list[str], inherited_override: bool = False
) -> list[tuple[str, list[str], str | None, bool]]:
    found: list[tuple[str, list[str], str | None, bool]] = []
    index = 0
    pending_override = False
    exported_override = inherited_override
    while index < len(parts):
        token = parts[index]
        base = token.rsplit("/", 1)[-1]
        if token in OPERATORS:
            pending_override = False
            index += 1
            continue
        if token == "export" and index + 1 < len(parts) and env_overrides_hooks(parts[index + 1]):
            exported_override = True
            index += 2
            continue
        if env_overrides_hooks(token):
            pending_override = True
            index += 1
            continue
        carried = pending_override or exported_override
        if base in SHELLS and index + 2 < len(parts) and parts[index + 1] in {"-c", "-lc"}:
            found.extend(mark_override(invocations(parts[index + 2], carried), carried))
            pending_override = False
            index += 3
            continue
        script_flag = "-c" if base in INTERPRETERS else "-e" if base in SCRIPT_INTERPRETERS else ""
        if script_flag and script_flag in parts[index + 1 : index + 6]:
            flag = parts.index(script_flag, index + 1)
            if flag + 1 < len(parts):
                found.extend(mark_override(embedded_commands(parts[flag + 1]), carried))
                pending_override = False
                index = flag + 2
                continue
        if base == "eval" and index + 1 < len(parts):
            rest = parts[index + 1 :]
            nested: list[tuple[str, list[str], str | None, bool]] = []
            for item in rest:
                if any(mark in item for mark in (" ", "\t", "\n", ";", "|", "&")):
                    nested.extend(invocations(item, carried))
            if len(rest) == 1:
                nested.extend(invocations(rest[0], carried))
            else:
                nested.extend(invocations_from_tokens(rest, carried))
            found.extend(mark_override(nested, carried))
            break
        if token == "git" or token.endswith("/git"):
            subcommand, args, repo, override, index = _subcommand(parts, index + 1)
            if subcommand and subcommand.startswith("!"):
                shell = subcommand[1:]
                if args:
                    shell = shell + " " + " ".join(shlex.quote(arg) for arg in args)
                found.extend(mark_override(invocations(shell, carried or override), carried or override))
            elif subcommand:
                found.append((subcommand, args, repo, override or carried))
            pending_override = False
            continue
        if "=" in token and not token.startswith("-"):
            index += 1
            continue
        pending_override = False
        index += 1
    return found


def config_overrides_hooks(value: str | None) -> bool:
    if value is None:
        return False
    if value == "SUBST" or value.startswith("$"):
        return True
    return value.lower().startswith("core.hookspath=")


def alias_definition(value: str) -> tuple[str, str] | None:
    if not value.lower().startswith("alias.") or "=" not in value:
        return None
    name, rest = value.split("=", 1)
    alias = name.split(".", 1)[1]
    if not alias:
        return None
    return alias, rest


def _subcommand(parts: list[str], index: int) -> tuple[str | None, list[str], str | None, bool, int]:
    repo = None
    override = False
    aliases: dict[str, str] = {}

    def remember(value: str | None) -> None:
        nonlocal override
        if config_overrides_hooks(value):
            override = True
        alias = alias_definition(value or "")
        if alias:
            aliases[alias[0].lower()] = alias[1]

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
        if token in {"-c", "--config-env"} and index + 1 < len(parts):
            remember(parts[index + 1])
            index += 2
            continue
        if token.startswith("-c") and token != "-c" and not token.startswith("--"):
            remember(token[2:])
            index += 1
            continue
        if token.startswith("--config-env="):
            remember(token.split("=", 1)[1])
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
        subcommand = token
        if subcommand.lower() in aliases:
            try:
                expanded = shlex.split(aliases[subcommand.lower()])
            except ValueError:
                expanded = aliases[subcommand.lower()].split()
            if expanded:
                subcommand = expanded[0]
                args = expanded[1:] + args
        return subcommand, args, repo, override, cursor
    return None, [], repo, override, index


def joined_literals(script: str) -> str:
    pattern = re.compile(r"""(['"])(.*?)\1\s*\+\s*(['"])(.*?)\3""")
    previous = None
    current = script
    while previous != current:
        previous = current
        current = pattern.sub(lambda match: match.group(1) + match.group(2) + match.group(4) + match.group(1), current)
    return current


def embedded_commands(script: str) -> list[tuple[str, list[str], str | None, bool]]:
    script = joined_literals(script)
    found = invocations(script)
    for single, double in re.findall(r"'([^']*)'|\"([^\"]*)\"", script):
        found.extend(invocations(single or double))
    for body in re.findall(r"\[([^\[\]]*)\]", script):
        words = [left or right for left, right in re.findall(r"'([^']*)'|\"([^\"]*)\"", body)]
        if words and (words[0] == "git" or words[0].endswith("/git")):
            found.extend(invocations(" ".join(shlex.quote(word) for word in words)))
    return found


def attached_value(arg: str, short_chars: set[str]) -> bool:
    if not arg.startswith("-") or arg.startswith("--") or arg == "-":
        return False
    cluster = arg[1:]
    marker = cluster.find("SUBST")
    for offset, char in enumerate(cluster):
        if marker >= 0 and offset >= marker:
            return False
        if char in short_chars:
            return True
    return marker < 0 and any(char in short_chars for char in cluster)


def flag_substitution(args: list[str], value_options: set[str], short_chars: set[str] | None = None) -> bool:
    short_chars = short_chars or set()
    index = 0
    while index < len(args):
        arg = args[index]
        if arg == "--":
            return False
        if arg in value_options:
            index += 2
            continue
        if arg.startswith("--") and "=" in arg and arg.split("=", 1)[0] in value_options | COMMIT_ATTACHED_VALUE:
            index += 1
            continue
        if attached_value(arg, short_chars):
            index += 1
            continue
        if "SUBST" in arg and (arg == "SUBST" or arg.startswith("-")):
            return True
        index += 1
    return False


def hooks_path_overridden(command: str) -> bool:
    return any(override for subcommand, _args, _repo, override in invocations(command) if subcommand in {"commit", "push"})


def commit_skips_hooks(args: list[str]) -> bool:
    if flag_substitution(args, COMMIT_WITH_VALUE, COMMIT_SHORT_VALUES):
        return True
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
    if any(arg == "--no-verify" or arg.startswith("--no-verify=") for arg in args):
        return True
    return flag_substitution(args, PUSH_WITH_VALUE, PUSH_SHORT_VALUES)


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
        if "--hard" in args:
            return True
        mode_seen = False
        revision_seen = False
        for arg in args:
            if arg == "--":
                return False
            if arg in RESET_MODES:
                mode_seen = True
                continue
            if arg.startswith("-"):
                if "SUBST" in arg:
                    return True
                continue
            if arg == "SUBST":
                if revision_seen or not mode_seen:
                    return True
                revision_seen = True
                continue
            revision_seen = True
        return False
    if subcommand == "clean":
        if clean_is_forced(args):
            return True
        dry_run = any(arg in {"-n", "--dry-run"} or (arg.startswith("-") and not arg.startswith("--") and "n" in arg[1:]) for arg in args)
        index = 0
        while index < len(args):
            arg = args[index]
            if arg == "--":
                return False
            if arg in {"-e", "--exclude"}:
                index += 2
                continue
            if arg.startswith("--exclude="):
                index += 1
                continue
            if arg.startswith("-") and not arg.startswith("--") and "e" in arg[1:] and arg[1:].index("e") < len(arg[1:]) - 1:
                index += 1
                continue
            if "SUBST" in arg and (arg == "SUBST" or arg.startswith("-")) and not dry_run:
                return True
            index += 1
        return False
    if subcommand == "stash":
        if args and args[0] in {"drop", "pop", "clear", "SUBST"}:
            return True
        return flag_substitution(args, {"-m", "--message"}, {"m"})
    return False
