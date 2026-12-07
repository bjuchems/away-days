"""Coordinate the installation and Docker operations behind each CLI command."""

import sys
from pathlib import Path

from .backup import backup
from .docker import Docker
from .installation import OPS_DIR, RELEASE


def run(installation, command, arguments, lock_fd):
    installation.validate_path()
    docker = Docker(installation.root, lock_fd)
    context = docker.check_engine()
    docker.check_project()

    if command in {"stop", "uninstall"}:
        stop_or_uninstall(installation, docker, command, context)
        return

    installation.check_release(command)
    supplied_settings = Path(arguments[0]) if command == "install" and arguments else None
    host, port = installation.configure(command, supplied_settings)
    docker.env.update(AD_HOST=host, AD_PORT=str(port))
    docker.compose("--profile", "setup", "config", "--quiet")

    starting = command in {"install", "start"}
    if starting:
        docker.check_keycloak_port(port)
    installation.check_storage(docker, command)

    if starting:
        start(installation, docker, install=command == "install")
    elif command == "migrate":
        print(f"Release {RELEASE} is current. No migrations to apply.")
    else:
        backup(docker, Path(arguments[0]), arguments[1])


def stop_or_uninstall(installation, docker, command, context):
    if not installation.release.is_file() and not installation.progress.is_dir():
        raise RuntimeError("Unrecognized installation.")
    if command == "stop":
        docker.compose("stop")
        return

    docker.show_project(context)
    print(f"Retaining the entire installation: {installation.root}")
    try:
        answer = input(f"Type {docker.project} to remove the listed resources: ")
    except EOFError:
        answer = ""
    if answer == docker.project:
        docker.compose("--profile", "setup", "down")
    else:
        print("Canceled.")


def start(installation, docker, install):
    docker.compose("up", "-d", "--wait", "--wait-timeout", "120", "postgres")
    if install:
        installation.record_system_id(docker.postgres_system_id())
        docker.compose("run", "--rm", "--no-deps", "-T", "provision-db")
    docker.compose("up", "-d", "--wait", "--wait-timeout", "240", "keycloak")
    if install:
        docker.run(sys.executable, str(OPS_DIR / "setup-identity.py"), check=True)
        installation.finish_install()

    host = docker.env["AD_HOST"]
    port = docker.env["AD_PORT"]
    print(f"Ready: PostgreSQL and Keycloak. Issuer: http://{host}:{port}/realms/master")
