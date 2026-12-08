"""Product and build identity for the Away Days checkout."""

import re
import subprocess
import sys
from pathlib import Path


CHECKOUT = Path(__file__).resolve().parents[2]
NUMBER = r"(?:0|[1-9][0-9]*)"
VERSION_PATTERN = re.compile(rf"{NUMBER}\.{NUMBER}\.{NUMBER}")


def product_version():
    version = (CHECKOUT / "VERSION").read_text(encoding="utf-8").strip()
    if not VERSION_PATTERN.fullmatch(version):
        raise RuntimeError("VERSION must contain a MAJOR.MINOR.PATCH product version.")
    return version


def git(*args):
    return subprocess.check_output(["git", "--no-optional-locks", "-C", str(CHECKOUT), *args], text=True).strip()


def build_version(version):
    if not (CHECKOUT / ".git").exists():
        return f"{version}-dev"
    revision = git("rev-parse", "--short=12", "HEAD")
    dirty = bool(git("status", "--porcelain", "--untracked-files=normal", "--ignore-submodules=none"))
    if not dirty:
        tags = git("tag", "--points-at", "HEAD", "--list", "v[0-9]*").splitlines()
        releases = [tag for tag in tags if VERSION_PATTERN.fullmatch(tag[1:])]
        if releases:
            if releases != [f"v{version}"]:
                raise RuntimeError(f"Release tag {', '.join(releases)} does not match VERSION ({version}).")
            return version
    suffix = ".dirty" if dirty else ""
    return f"{version}-dev.g{revision}{suffix}"


if __name__ == "__main__":
    try:
        print(build_version(product_version()))
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
