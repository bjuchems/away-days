"""Docker and Compose commands scoped to one installation."""

import hashlib
import os
import re
import socket
import subprocess
import time

from .installation import CONTAINER_DIR, KEYCLOAK_IMAGE, POSTGRES_IMAGE


class Docker:
    def __init__(self, root, lock_fd):
        self.root = root
        self.lock_fd = lock_fd
        digest = hashlib.sha256(os.fsencode(root)).hexdigest()[:16]
        self.project = f"away-days-{digest}"
        self.project_filter = f"label=com.docker.compose.project={self.project}"
        self.env = {
            **os.environ,
            "AD_ROOT": str(root),
            "AD_SOURCE": str(CONTAINER_DIR.parent.parent),
            "AD_UI_PORT": "4200",
            "AD_ADMIN_USERNAME": "Administrator",
            "AD_CONTAINER_DIR": str(CONTAINER_DIR),
            "AD_POSTGRES_IMAGE": POSTGRES_IMAGE,
            "AD_KEYCLOAK_IMAGE": KEYCLOAK_IMAGE,
            "AD_UID": str(os.getuid()),
            "AD_GID": str(os.getgid()),
            "AD_HOST": "away-days.test",
            "AD_PORT": "8080",
        }

    def run(self, *args, **options):
        return subprocess.run(
            args, env=self.env, pass_fds=(self.lock_fd,), **options
        )

    def output(self, *args, **options):
        result = self.run(*args, check=True, stdout=subprocess.PIPE, text=True, **options)
        return result.stdout.rstrip("\n")

    def compose(self, *args, capture=False):
        command = (
            "docker", "compose", "--env-file", os.devnull, "--project-directory", str(self.root),
            "--project-name", self.project, "-f", str(CONTAINER_DIR / "compose.yaml"), *args,
        )
        if capture:
            return self.output(*command, stdin=subprocess.DEVNULL)
        self.run(*command, stdin=subprocess.DEVNULL, check=True)

    def check_engine(self):
        try:
            version = self.output("docker", "compose", "version", "--short")
        except (OSError, subprocess.CalledProcessError):
            raise RuntimeError("Docker Compose 2.20 or newer is required.") from None
        parts = re.match(r"^v?([0-9]+)\.([0-9]+)(?:\.|$)", version)
        if not parts:
            raise RuntimeError("Unrecognized Docker Compose version.")
        if tuple(map(int, parts.groups())) < (2, 20):
            raise RuntimeError("Docker Compose 2.20 or newer is required.")

        context = self.output("docker", "context", "show")
        endpoint = self.output("docker", "context", "inspect", context, "--format", "{{.Endpoints.docker.Host}}")
        if not self.env.get("DOCKER_CONTEXT") and self.env.get("DOCKER_HOST"):
            endpoint = self.env["DOCKER_HOST"]
        if not endpoint.startswith("unix://"):
            raise RuntimeError("Select a local Unix-socket Docker context for host bind mounts.")
        try:
            engine = self.output("docker", "info", "--format", "{{.OSType}}")
        except subprocess.CalledProcessError:
            raise RuntimeError("A reachable Linux container engine is required.") from None
        if "linux" not in engine.splitlines():
            raise RuntimeError("A reachable Linux container engine is required.")
        return context

    def check_project(self):
        try:
            containers = self.output("docker", "ps", "-aq", "--filter", self.project_filter)
        except subprocess.CalledProcessError:
            raise RuntimeError("Cannot inspect Docker project.") from None
        for container in containers.split():
            owner = self.output(
                "docker", "inspect", "-f",
                '{{index .Config.Labels "com.docker.compose.project.working_dir"}}', container,
            )
            if owner != str(self.root):
                raise RuntimeError(f"Project {self.project} already belongs to another installation.")

    def previous_management_containers(self, running_only=False):
        return self.output(
            "docker", "ps", "-q" if running_only else "-aq", "--filter", self.project_filter,
            "--filter", "label=com.docker.compose.service=user-management",
        ).splitlines()

    def show_project(self, context):
        print(f"Docker context: {context}\nCompose project: {self.project}\nContainers:", flush=True)
        self.run(
            "docker", "ps", "-a", "--filter", self.project_filter, "--format", "  {{.Names}}",
            check=True,
        )
        print("Networks:", flush=True)
        self.run(
            "docker", "network", "ls", "--filter", self.project_filter, "--format", "  {{.Name}}",
            check=True,
        )

    def postgres_system_id(self):
        try:
            control_data = self.compose(
                "run", "--rm", "--no-deps", "-T", "--entrypoint", "pg_controldata",
                "postgres", "/var/lib/postgresql/data/cluster", capture=True,
            )
        except subprocess.CalledProcessError:
            raise RuntimeError("Cannot verify PostgreSQL control data.") from None
        return "\n".join(
            line.partition(":")[2].lstrip(" ") for line in control_data.splitlines()
            if line.startswith("Database system identifier:")
        )

    def check_keycloak_port(self, port):
        container = self.compose("ps", "--status", "running", "-q", "keycloak", capture=True)
        if container:
            published = self.run(
                "docker", "port", container, f"{port}/tcp", stdout=subprocess.PIPE,
                stderr=subprocess.DEVNULL, text=True,
            )
            if f"127.0.0.1:{port}" in published.stdout.splitlines():
                return

        for attempt in range(6):
            with socket.socket() as sock:
                sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                try:
                    sock.bind(("127.0.0.1", port))
                    sock.listen(1)
                    return
                except OSError:
                    if attempt == 5:
                        raise RuntimeError("KEYCLOAK_PORT is unavailable on loopback.") from None
            time.sleep(0.5)
