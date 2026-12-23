"""Per-conversation git snapshot for the session-save stop hook."""

from __future__ import annotations

import hashlib
import json
import subprocess
from pathlib import Path


def git(root: Path, *args: str) -> str:
    result = subprocess.run(
        ["git", *args], cwd=root, check=False, capture_output=True, text=True
    )
    return result.stdout if result.returncode == 0 else ""


def conversation_key(data: dict) -> str:
    return str(data.get("conversation_id") or data.get("session_id") or "workspace")


def snapshot_path(root: Path, data: dict) -> Path:
    digest = hashlib.sha256(f"{root.resolve()}:{conversation_key(data)}".encode()).hexdigest()[:16]
    folder = Path("/tmp/ms-registration-harness")
    folder.mkdir(parents=True, exist_ok=True)
    return folder / f"{digest}.json"


def interesting(path: str) -> bool:
    return path.endswith(".java") or path.startswith("specs/")


def fingerprints(root: Path, status: str) -> dict[str, str]:
    found: dict[str, str] = {}
    for line in status.splitlines():
        path = line[3:].strip()
        if " -> " in path:
            path = path.split(" -> ", 1)[1]
        if not interesting(path):
            continue
        file_path = root / path
        if file_path.is_file():
            found[path] = hashlib.sha256(file_path.read_bytes()).hexdigest()
        else:
            found[path] = "missing"
    return found


def capture(root: Path) -> dict:
    status = git(root, "status", "--porcelain")
    return {
        "head": git(root, "rev-parse", "HEAD").strip(),
        "status": status,
        "fingerprints": fingerprints(root, status),
    }


def write_snapshot(root: Path, data: dict) -> None:
    try:
        snapshot_path(root, data).write_text(json.dumps(capture(root)), encoding="utf-8")
    except OSError:
        return


def load_snapshot(root: Path, data: dict) -> dict | None:
    path = snapshot_path(root, data)
    if not path.is_file():
        return None
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return None
    return payload if isinstance(payload, dict) else None
