"""Per-conversation git snapshot for the session-save stop hook."""

from __future__ import annotations

import hashlib
import json
import os
import stat
import subprocess
import tempfile
from pathlib import Path

SNAPSHOT_DIR = (
    Path(tempfile.gettempdir()) / "ms-registration-harness"
    if os.name == "nt"
    else Path("/tmp/ms-registration-harness")
)


def git(root: Path, *args: str) -> str:
    result = subprocess.run(
        ["git", *args], cwd=root, check=False, capture_output=True, text=True
    )
    return result.stdout if result.returncode == 0 else ""


def conversation_key(data: dict) -> str:
    return str(data.get("conversation_id") or data.get("session_id") or "workspace")


def snapshot_dir() -> Path:
    if SNAPSHOT_DIR.is_symlink():
        raise OSError("snapshot directory is a symlink")
    SNAPSHOT_DIR.mkdir(mode=0o700, exist_ok=True)
    info = SNAPSHOT_DIR.stat()
    if not stat.S_ISDIR(info.st_mode):
        raise OSError("snapshot directory is not private")
    if hasattr(os, "getuid") and info.st_uid != os.getuid():
        raise OSError("snapshot directory is not private")
    if os.name != "nt":
        os.chmod(SNAPSHOT_DIR, 0o700)
    for child in SNAPSHOT_DIR.iterdir():
        if child.is_symlink() or not child.is_file():
            continue
        if hasattr(os, "getuid") and child.stat().st_uid != os.getuid():
            continue
        if os.name != "nt":
            os.chmod(child, 0o600)
    return SNAPSHOT_DIR


def snapshot_path(root: Path, data: dict) -> Path:
    digest = hashlib.sha256(f"{root.resolve()}:{conversation_key(data)}".encode()).hexdigest()[:16]
    return snapshot_dir() / f"{digest}.json"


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
        path = snapshot_path(root, data)
        flags = os.O_WRONLY | os.O_CREAT | os.O_TRUNC
        if hasattr(os, "O_NOFOLLOW"):
            flags |= os.O_NOFOLLOW
        fd = os.open(path, flags, 0o600)
        try:
            if hasattr(os, "fchmod"):
                os.fchmod(fd, 0o600)
            with os.fdopen(fd, "w", encoding="utf-8") as handle:
                fd = -1
                handle.write(json.dumps(capture(root)))
        finally:
            if fd >= 0:
                os.close(fd)
    except (OSError, AttributeError):
        return


def load_snapshot(root: Path, data: dict) -> dict | None:
    try:
        path = snapshot_path(root, data)
    except (OSError, AttributeError):
        return None
    if path.is_symlink() or not path.is_file():
        return None
    info = path.stat()
    if hasattr(os, "getuid") and info.st_uid != os.getuid():
        return None
    if os.name != "nt" and info.st_mode & (stat.S_IRWXG | stat.S_IRWXO):
        return None
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return None
    return payload if isinstance(payload, dict) else None
