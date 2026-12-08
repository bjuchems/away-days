"""Read settings as data and stage credentials before Docker runs."""

import os
import re
import secrets
import shutil
import tempfile
from pathlib import Path


BUNDLED_BLOCKLIST = Path(__file__).resolve().parents[1] / "containers" / "password-blacklists" / "blocked-passwords.txt"
BLOCKLIST_LICENSE = "LICENSE.ignis-100K"
CREDENTIAL_FILES = {
    "POSTGRES_PASSWORD_FILE": "postgres-password",
    "KEYCLOAK_DB_PASSWORD_FILE": "keycloak-db-password",
    "BOOTSTRAP_CLIENT_SECRET_FILE": "bootstrap-client-secret",
    "SETUP_CLIENT_SECRET_FILE": "setup-client-secret",
}
APPLICATION_CREDENTIALS = {
    "USER_DB_PASSWORD_FILE": "user-db-password",
    "GENERAL_DATA_CLIENT_SECRET_FILE": "general-data-client-secret",
    "IDENTITY_CLIENT_SECRET_FILE": "identity-client-secret",
}
HOST_LABEL = r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
HOSTNAME = re.compile(rf"{HOST_LABEL}(?:\.{HOST_LABEL})+")


def atomic_write(path, data):
    temporary = None
    try:
        with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as output:
            temporary = Path(output.name)
            output.write(data)
            output.flush()
            os.fsync(output.fileno())
        temporary.replace(path)
    finally:
        if temporary is not None:
            temporary.unlink(missing_ok=True)


def read_credential(path):
    if not path.is_file():
        raise ValueError()
    value = path.read_bytes()
    if value.endswith(b"\n"):
        value = value[:-1]
    if not value or any(char in value for char in (b"\0", b"\n", b"\r")):
        raise ValueError()
    value.decode("utf-8")
    return value


def parse_settings(data, errors):
    known = {"KEYCLOAK_HOST", "KEYCLOAK_PORT", "ADMIN_USERNAME", "ADMIN_UI_PORT",
             "PASSWORD_PREVENT_REUSE", "PASSWORD_BLOCKLIST_ENABLED", *CREDENTIAL_FILES, *APPLICATION_CREDENTIALS}
    values = {}
    for number, line in enumerate(data.decode("utf-8").splitlines(), 1):
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        key, separator, value = line.partition("=")
        if not separator or key not in known or key in values:
            errors.append(f"Invalid or duplicate setting on line {number}")
        else:
            values[key] = value
    return values


def validate_address(values, errors):
    host = values.get("KEYCLOAK_HOST", "")
    port = values.get("KEYCLOAK_PORT", "")
    if len(host) > 253 or not HOSTNAME.fullmatch(host):
        errors.append("KEYCLOAK_HOST must be a DNS hostname with a domain")
    if not re.fullmatch(r"[1-9][0-9]{0,4}", port) or not 1024 <= int(port) <= 65535 or port == "9000":
        errors.append("KEYCLOAK_PORT must be 1024–65535 and different from management port 9000")
    return host, port


def collect_credentials(root, values, initialize, upgrade, errors):
    pending = {}
    for key, name in {**CREDENTIAL_FILES, **APPLICATION_CREDENTIALS}.items():
        destination = root / "secrets" / name
        try:
            if destination.is_symlink():
                raise ValueError()
            if destination.exists() or not (initialize or (upgrade and key in APPLICATION_CREDENTIALS)):
                read_credential(destination)
            elif values.get(key):
                supplied = Path(values[key])
                if not supplied.is_absolute():
                    raise ValueError()
                pending[destination] = read_credential(supplied)
            else:
                pending[destination] = secrets.token_hex(32).encode()
        except (ValueError, OSError):
            errors.append(f"{key}: missing or invalid single-line credential file")
    return pending


def new_install_settings(data):
    if any(line.startswith(b"PASSWORD_BLOCKLIST_ENABLED=") for line in data.splitlines()):
        return data
    separator = b"" if data.endswith(b"\n") else b"\n"
    return data + separator + b"PASSWORD_BLOCKLIST_ENABLED=true\n"


def password_policy_settings(root, source, values, new_install, errors):
    prevent_reuse = values.get("PASSWORD_PREVENT_REUSE", "true")
    blocklist_enabled = values.get("PASSWORD_BLOCKLIST_ENABLED", "false")
    for key, value in (("PASSWORD_PREVENT_REUSE", prevent_reuse), ("PASSWORD_BLOCKLIST_ENABLED", blocklist_enabled)):
        if value not in {"true", "false"}:
            errors.append(f"{key} must be true or false")
    blocklists = root / "config" / "password-blacklists"
    blocklist = blocklists / "blocked-passwords.txt"
    supplied = source.parent / "password-blacklists" / blocklist.name
    if blocklists.is_symlink() or blocklist.is_symlink():
        errors.append("Unexpected symlink in the installed password blocklist path")
    blocklist_source = None
    if new_install and not blocklist.exists():
        blocklist_source = supplied if supplied.exists() or supplied.is_symlink() else BUNDLED_BLOCKLIST
    selected = blocklist_source or blocklist
    if not selected.is_file() or not os.access(selected, os.R_OK) or selected.stat().st_size == 0:
        if blocklist_enabled == "true":
            errors.append(f"The password blocklist must be a readable, nonempty file at {selected}")
        blocklist_source = None
    return prevent_reuse, blocklist_enabled, blocklist_source


def stage_installation(root, settings, credentials, blocklist_source):
    (root / ".away-days-installing").mkdir(mode=0o700, exist_ok=True)
    for folder in ("config", "secrets", "postgres"):
        (root / folder).mkdir(mode=0o700, exist_ok=True)
    config = root / "config" / ".env"
    if blocklist_source is not None:
        directory = config.parent / "password-blacklists"
        directory.mkdir(mode=0o700, exist_ok=True)
        if blocklist_source.resolve() == BUNDLED_BLOCKLIST:
            atomic_write(directory / BLOCKLIST_LICENSE, BUNDLED_BLOCKLIST.with_name(BLOCKLIST_LICENSE).read_bytes())
        with tempfile.NamedTemporaryFile(dir=directory) as temporary:
            with blocklist_source.open("rb") as entries:
                shutil.copyfileobj(entries, temporary)
            temporary.flush()
            os.link(temporary.name, directory / blocklist_source.name)
    if not config.exists():
        atomic_write(config, settings)
    for path, value in credentials.items():
        atomic_write(path, value + b"\n")


def prepare_settings(root, source, initialize, upgrade=False):
    try:
        data = source.read_bytes()
        new_install = initialize and not (root / "config" / ".env").exists()
        if new_install:
            data = new_install_settings(data)
        errors = []
        values = parse_settings(data, errors)
        host, port = validate_address(values, errors)
        ui_port = values.get("ADMIN_UI_PORT", "4200")
        username = values.get("ADMIN_USERNAME", "Administrator")
        if not username.strip() or len(username) > 255:
            errors.append("ADMIN_USERNAME must be a nonempty login name of at most 255 characters")
        if not re.fullmatch(r"[1-9][0-9]{0,4}", ui_port) or not 1024 <= int(ui_port) <= 65535 or ui_port == port:
            errors.append("ADMIN_UI_PORT must be 1024–65535 and different from KEYCLOAK_PORT")
        credentials = collect_credentials(root, values, initialize, upgrade, errors)
        prevent_reuse, blocklist_enabled, blocklist_source = password_policy_settings(
            root, source, values, new_install, errors
        )
        if errors:
            raise RuntimeError("\n".join(errors))
        if initialize or upgrade:
            stage_installation(root, data, credentials, blocklist_source)
        (root / "config" / "password-blacklists").mkdir(mode=0o700, exist_ok=True)
        if (root / "secrets" / "administrator").is_symlink():
            raise RuntimeError("Unexpected symlink in the administrator credential directory.")
        (root / "secrets" / "administrator").mkdir(mode=0o700, exist_ok=True)
        return host, int(port), int(ui_port), username, prevent_reuse, blocklist_enabled
    except (OSError, UnicodeError):
        raise RuntimeError("Cannot read the settings or prepare the installation files.") from None
