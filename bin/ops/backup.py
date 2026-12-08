"""Stream a cold archive through age and restore the previously running services."""

import os
import shutil
import subprocess
import sys
import tempfile


def validate_destination(root, destination, recipient):
    if shutil.which("age") is None:
        raise RuntimeError("Install age to create encrypted backups.")
    if not recipient.startswith("age1"):
        raise RuntimeError("Supply an age public recipient (age1...).")
    try:
        subprocess.run(
            ["age", "-r", recipient], stdin=subprocess.DEVNULL,
            stdout=subprocess.DEVNULL, check=True,
        )
    except subprocess.CalledProcessError:
        raise RuntimeError("Invalid age recipient.") from None

    destination = destination.parent.resolve(strict=True) / destination.name
    if root == destination or root in destination.parents or destination.exists() or destination.is_symlink():
        raise RuntimeError("Choose a new backup file outside the installation.")
    return destination


def stream_archive(root, recipient, output, lock_fd):
    tar = ["tar", "-C", str(root), "-cf", "-", "config", "secrets", "postgres"]
    with subprocess.Popen(
        tar, env={**os.environ, "COPYFILE_DISABLE": "1"}, pass_fds=(lock_fd,),
        stdout=subprocess.PIPE,
    ) as archive:
        try:
            with archive.stdout:
                subprocess.run(
                    ["age", "-r", recipient], stdin=archive.stdout, stdout=output,
                    check=True, pass_fds=(lock_fd,),
                )
            if archive.wait() != 0:
                raise RuntimeError("tar failed to read the installation. The backup was not published.")
        except BaseException:
            if archive.poll() is None:
                archive.kill()
            raise


def restart_services(docker, running, previous_management):
    failures = []
    for service in ("postgres", "keycloak", "user-management-service", "admin-ui"):
        if service == "user-management-service" and previous_management:
            try:
                docker.run("docker", "start", *previous_management, check=True)
            except (OSError, subprocess.CalledProcessError) as error:
                print(f"Could not restart previous User Management container after backup: {error}", file=sys.stderr)
                failures.append(service)
        if service in running:
            try:
                docker.compose("up", "-d", "--wait", "--wait-timeout", "240", service)
            except (OSError, subprocess.CalledProcessError) as error:
                print(f"Could not restart {service} after backup: {error}", file=sys.stderr)
                failures.append(service)
    return failures


def backup(docker, destination, recipient):
    destination = validate_destination(docker.root, destination, recipient)
    running = docker.compose("ps", "--status", "running", "--services", capture=True).splitlines()
    previous_management = docker.previous_management_containers(running_only=True)
    with tempfile.NamedTemporaryFile(dir=destination.parent, prefix=".away-days-backup.") as output:
        try:
            if previous_management:
                docker.run("docker", "stop", *previous_management, check=True)
            docker.compose("stop", "-t", "90", "admin-ui", "user-management-service", "keycloak", "postgres")
            stream_archive(docker.root, recipient, output, docker.lock_fd)
            os.link(output.name, destination)
            print(f"Encrypted backup: {destination}")
        finally:
            failed = sys.exc_info()[0] is not None
            if restart_services(docker, running, previous_management) and not failed:
                raise RuntimeError("The archive was created, but service recovery failed.")
