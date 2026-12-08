"""Coordinate the installation and Docker operations behind each CLI command."""

import subprocess
import sys
from pathlib import Path

from .backup import backup
from .docker import Docker
from .installation import INSTALLATION_FORMAT, OPS_DIR, read_record
from .version import build_version, product_version


def run(installation, command, arguments, lock_fd):
    installation.validate_path()
    docker = Docker(installation.root, lock_fd)
    context = docker.check_engine()
    docker.check_project()

    if command in {"stop", "uninstall"}:
        stop_or_uninstall(installation, docker, command, context)
        return

    installation.check_format(command)
    if command == "migrate" and read_record(installation.format_record) == "1":
        command = "install"
    version = product_version()
    docker.env["AD_BUILD_VERSION"] = build_version(version)
    supplied_settings = Path(arguments[0]) if command == "install" and arguments else None
    host, port, ui_port, username, prevent_reuse, blocklist_enabled = installation.configure(command, supplied_settings)
    docker.env.update(AD_HOST=host, AD_PORT=str(port), AD_UI_PORT=str(ui_port), AD_ADMIN_USERNAME=username,
                      AD_PASSWORD_PREVENT_REUSE=prevent_reuse, AD_PASSWORD_BLOCKLIST_ENABLED=blocklist_enabled)
    docker.compose("--profile", "setup", "config", "--quiet")

    starting = command in {"install", "start"}
    if starting:
        docker.check_keycloak_port(port)
    installation.check_storage(docker, command)

    if starting:
        start(installation, docker, install_version=version if command == "install" else None)
    elif command == "provision":
        if docker.previous_management_containers(running_only=True):
            setup(docker, "-e", "MANAGEMENT_URL=http://user-management:8080")
        else:
            setup(docker)
    elif command == "migrate":
        print(f"Installation format {INSTALLATION_FORMAT} is current. No migrations to apply.")
    else:
        backup(docker, Path(arguments[0]), arguments[1])


def stop_or_uninstall(installation, docker, command, context):
    if not installation.format_record.is_file() and not installation.progress.is_dir():
        raise RuntimeError("Unrecognized installation.")
    if command == "stop":
        previous = docker.previous_management_containers(running_only=True)
        if previous:
            docker.run("docker", "stop", *previous, check=True)
        docker.compose("stop")
        return

    docker.show_project(context)
    print(f"Retaining the entire installation: {installation.root}")
    try:
        answer = input(f"Type {docker.project} to remove the listed resources: ")
    except EOFError:
        answer = ""
    if answer == docker.project:
        docker.compose("--profile", "setup", "down", "--remove-orphans")
    else:
        print("Canceled.")


def setup(docker, *options):
    docker.compose("run", "--rm", "--no-deps", "-T", *options, "general-data-service")


def start(installation, docker, install_version):
    install = install_version is not None
    docker.compose("up", "-d", "--wait", "--wait-timeout", "120", "postgres")
    if install:
        installation.record_system_id(docker.postgres_system_id())
        docker.compose("run", "--rm", "--no-deps", "-T", "provision-db")
    docker.compose("up", "-d", "--wait", "--wait-timeout", "240", "keycloak")
    if install:
        docker.run(sys.executable, str(OPS_DIR / "setup-identity.py"), check=True)
        docker.compose("--profile", "setup", "build", "general-data-service", "user-management-service", "admin-ui")

    previous = docker.previous_management_containers()
    running = docker.previous_management_containers(running_only=True) if previous else []
    if running:
        docker.run("docker", "stop", *running, check=True)
    try:
        docker.compose("up", "-d", "--wait", "--wait-timeout", "180", "user-management-service")
    except (OSError, subprocess.CalledProcessError):
        if running:
            docker.compose("stop", "user-management-service")
            docker.run("docker", "start", *running, check=True)
        raise
    if previous:
        docker.run("docker", "rm", *previous, check=True)
    if install:
        setup(docker)
    docker.compose("up", "-d", "--wait", "--wait-timeout", "60", "admin-ui")
    if install:
        installation.finish_install(install_version)

    host = docker.env["AD_HOST"]
    port = docker.env["AD_PORT"]
    print(f"Ready: Admin UI at http://localhost:{docker.env['AD_UI_PORT']}/account. Issuer: http://{host}:{port}/realms/away-days")
    print(f"If your browser cannot resolve {host}, add '127.0.0.1 {host}' to /etc/hosts on the machine running the browser.")
