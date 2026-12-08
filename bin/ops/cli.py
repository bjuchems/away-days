"""Command-line validation and locking for the host operations."""

import fcntl
import os
import signal
import subprocess
import sys
from contextlib import contextmanager
from pathlib import Path

from .installation import Installation
from .lifecycle import run
from .version import build_version, product_version


USAGE = """Usage: away-days COMMAND /absolute/installation-directory [arguments]
       away-days version [/absolute/installation-directory]

  install    [settings-file]          Install or resume this release
  provision                           Run OAuth client and administrator provisioning
  start                               Start an installed release
  stop                                Stop services and retain all data
  uninstall                           Confirm removal of containers and network
  backup     ARCHIVE AGE-RECIPIENT    Create an encrypted cold backup
  migrate                             Check or migrate the installation format"""

COMMANDS = {"install", "start", "stop", "uninstall", "backup", "migrate", "provision", "version"}


def validate_arguments(command, arguments):
    if command == "install":
        if len(arguments) > 1:
            raise RuntimeError("install accepts one optional settings file.")
    elif command == "backup":
        if len(arguments) != 2:
            raise RuntimeError("backup requires an output archive and an age recipient.")
    elif arguments:
        raise RuntimeError(f"Unexpected arguments for {command}.")


@contextmanager
def installation_lock(root):
    fd = os.open(root, os.O_RDONLY | os.O_DIRECTORY)
    try:
        try:
            fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            raise RuntimeError("Another Away Days operation is using this installation.") from None
        yield fd
    finally:
        os.close(fd)


class Interrupted(Exception):
    def __init__(self, signum):
        self.signum = signum


def interrupt(signum, _frame):
    raise Interrupted(signum)


def show_checkout_version():
    version = product_version()
    print(f"Checkout product version: {version}")
    print(f"Checkout build: {build_version(version)}")


def main():
    arguments = sys.argv[1:]
    if arguments and arguments[0] in {"-h", "--help", "help"}:
        print(USAGE)
        return 0
    if not arguments or arguments[0] not in COMMANDS:
        print(USAGE, file=sys.stderr)
        return 2
    os.umask(0o077)
    signal.signal(signal.SIGINT, interrupt)
    signal.signal(signal.SIGTERM, interrupt)
    try:
        if arguments == ["version"]:
            show_checkout_version()
            return 0
        command, *operands = arguments
        root = Path(operands[0]) if operands else None
        if root is None or not root.is_absolute() or not root.is_dir():
            print("Supply an existing installation directory using its absolute path.", file=sys.stderr)
            return 2
        root = root.resolve(strict=True)
        with installation_lock(root) as lock_fd:
            command_args = operands[1:]
            validate_arguments(command, command_args)
            installation = Installation(root)
            if command == "version":
                installation.validate_path()
                show_checkout_version()
                installation.show_version()
            else:
                run(installation, command, command_args, lock_fd)
    except Interrupted as error:
        return 128 + error.signum
    except subprocess.CalledProcessError as error:
        return error.returncode if error.returncode > 0 else 128 - error.returncode
    except (RuntimeError, OSError) as error:
        print(error, file=sys.stderr)
        return 1
    return 0
