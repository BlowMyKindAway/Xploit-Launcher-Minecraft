"""Shared version lookup for the dev scripts.

<module>/gradle.properties (e.g. launcher/gradle.properties) is the single
source of truth; nothing else should hardcode a version.
"""

from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent


def read_module_version(module_dir):
    """Return version= from <module_dir>/gradle.properties, or None if absent."""
    props = Path(module_dir) / "gradle.properties"
    if not props.exists():
        return None
    for line in props.read_text(encoding="utf-8").splitlines():
        key, sep, value = line.partition("=")
        if sep and key.strip() == "version":
            return value.strip()
    return None
