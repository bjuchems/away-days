"""The installation layout, version records, and PostgreSQL identity checks."""

import re
from pathlib import Path

from .settings import atomic_write, new_install_settings, prepare_settings
from .version import CHECKOUT


OPS_DIR = Path(__file__).resolve().parent
BIN_DIR = OPS_DIR.parent
CONTAINER_DIR = BIN_DIR / "containers"
INSTALLATION_FORMAT = "2"
POSTGRES_IMAGE = "postgres:17.12-bookworm"
KEYCLOAK_IMAGE = "quay.io/keycloak/keycloak:26.8.2"
IMAGES = f"{POSTGRES_IMAGE}\n{KEYCLOAK_IMAGE}"


def is_empty_directory(path):
    return path.is_dir() and next(path.iterdir(), None) is None


def read_record(path):
    return path.read_bytes().decode("utf-8", errors="replace").rstrip("\n")


class Installation:
    def __init__(self, root):
        self.root = root
        self.config = root / "config"
        self.storage = root / "postgres"
        self.progress = root / ".away-days-installing"
        self.settings = self.config / ".env"
        self.format_record = self.config / "release"
        self.product_record = self.config / "product-version"
        self.images = self.config / "images"
        self.system_id = self.config / "system-id"

    def validate_path(self):
        if CHECKOUT == self.root or CHECKOUT in self.root.parents:
            raise RuntimeError("Use an installation directory outside the checkout.")
        for path in (
            self.config, self.storage, self.root / "secrets", self.progress,
            self.storage / "cluster", self.settings, self.system_id, self.format_record, self.product_record, self.images,
        ):
            if path.is_symlink():
                raise RuntimeError(f"Unexpected symlink in the installation: {path}")

    def show_version(self):
        if self.format_record.is_file():
            installed = read_record(self.product_record) if self.product_record.is_file() else "not recorded"
            print(f"Installed product version: {installed}")
            print(f"Installed format: {read_record(self.format_record)}")
        else:
            print("Installed product version: no completed installation")

    def check_format(self, command):
        if not self.format_record.is_file():
            if command != "install":
                raise RuntimeError("Installation is incomplete. Run install with this directory first.")
            return

        installed = read_record(self.format_record)
        print(f"Installed format {installed}; target format {INSTALLATION_FORMAT}.", flush=True)
        if installed != INSTALLATION_FORMAT and not (installed == "1" and command in {"install", "migrate"}):
            raise RuntimeError(f"Installation format {installed} requires migration or a matching checkout.")
        if not self.images.is_file() or read_record(self.images) != IMAGES:
            raise RuntimeError(
                "Installed images differ from this release. Use the matching checkout and saved configuration."
            )

    def configure(self, command, supplied_settings):
        source = self.settings
        initialize = False
        if command == "install" and not self.format_record.is_file():
            if not self.progress.is_dir() and not is_empty_directory(self.root):
                raise RuntimeError(
                    "First install requires an empty directory or a recognized interrupted installation."
                )
            if not source.is_file():
                source = supplied_settings or CONTAINER_DIR / ".env.example"
            initialize = not self.system_id.exists() and (
                not self.storage.exists() or is_empty_directory(self.storage)
            )

        if supplied_settings is not None and source != supplied_settings:
            if not supplied_settings.is_file() or not source.is_file():
                raise RuntimeError("Installation already has settings. Edit config/.env.")
            supplied = supplied_settings.read_bytes()
            if source.read_bytes() not in (supplied, new_install_settings(supplied)):
                raise RuntimeError("Installation already has settings. Edit config/.env.")
        upgrade = command == "install" and self.format_record.is_file() and read_record(self.format_record) == "1"
        return prepare_settings(self.root, source, initialize, upgrade)

    def check_storage(self, docker, command):
        if not self.storage.is_dir():
            raise RuntimeError("PostgreSQL storage is missing. Restore the installation directory.")
        version = self.storage / "cluster" / "PG_VERSION"
        if not version.is_file():
            first_start = (
                command == "install" and self.progress.is_dir()
                and not self.format_record.is_file() and not self.system_id.exists()
            )
            if not first_start or not is_empty_directory(self.storage):
                raise RuntimeError(
                    "PostgreSQL storage is empty or unrecognized. Restore it before startup."
                )
            return

        if read_record(version) != "17":
            raise RuntimeError("PostgreSQL major version mismatch.")
        current = docker.postgres_system_id()
        if not re.fullmatch(r"[0-9]+", current):
            raise RuntimeError("Invalid PostgreSQL system identifier.")
        if self.system_id.is_file():
            if current != read_record(self.system_id):
                raise RuntimeError("PostgreSQL system identifier mismatch. Check the installation directory.")
        elif not self.progress.is_dir() or self.format_record.is_file():
            raise RuntimeError("Missing recorded PostgreSQL system identifier.")

    def record_system_id(self, current):
        if not re.fullmatch(r"[0-9]+", current):
            raise RuntimeError("Cannot record PostgreSQL system identifier.")
        if not self.system_id.is_file():
            self.record(self.system_id, current)

    def finish_install(self, version):
        self.record(self.images, IMAGES)
        self.record(self.format_record, INSTALLATION_FORMAT)
        self.record(self.product_record, version)
        if self.progress.is_dir():
            self.progress.rmdir()

    @staticmethod
    def record(path, value):
        atomic_write(path, (value + "\n").encode())
