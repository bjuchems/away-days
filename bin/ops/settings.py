"""Read settings as data and stage credentials before Docker runs."""

import os
import re
import secrets
import tempfile
from pathlib import Path


CREDENTIAL_FILES = {
    "POSTGRES_PASSWORD_FILE": "postgres-password",
    "KEYCLOAK_DB_PASSWORD_FILE": "keycloak-db-password",
    "BOOTSTRAP_CLIENT_SECRET_FILE": "bootstrap-client-secret",
    "SETUP_CLIENT_SECRET_FILE": "setup-client-secret",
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
    known = {"KEYCLOAK_HOST", "KEYCLOAK_PORT", *CREDENTIAL_FILES}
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


def collect_credentials(root, values, initialize, errors):
    pending = {}
    for key, name in CREDENTIAL_FILES.items():
        destination = root / "secrets" / name
        try:
            if destination.is_symlink():
                raise ValueError()
            if destination.exists() or not initialize:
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


def stage_installation(root, settings, credentials):
    (root / ".away-days-installing").mkdir(mode=0o700, exist_ok=True)
    for folder in ("config", "secrets", "postgres"):
        (root / folder).mkdir(mode=0o700, exist_ok=True)
    config = root / "config" / ".env"
    if not config.exists():
        atomic_write(config, settings)
    for path, value in credentials.items():
        atomic_write(path, value + b"\n")


def prepare_settings(root, source, initialize):
    try:
        data = source.read_bytes()
        errors = []
        values = parse_settings(data, errors)
        host, port = validate_address(values, errors)
        credentials = collect_credentials(root, values, initialize, errors)
        if errors:
            raise RuntimeError("\n".join(errors))
        if initialize:
            stage_installation(root, data, credentials)
        return host, int(port)
    except (OSError, UnicodeError):
        raise RuntimeError("Cannot read the settings or prepare the installation files.") from None
