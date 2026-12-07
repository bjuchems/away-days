# Away Days

Away Days is an employee holiday management project for small businesses. It aims to give employees a place to request time off and managers a clear view of who's away when.

## Motivation

My wife runs a doctor's practice and needs a tool to manage holidays for her employees. That seemed like the perfect starting point for a personal coding project.

I'm using Away Days to test my ability to guide AI coding agents through the development of a full-stack application. I expect most, if not all, of the code in this repository to be AI-generated.

I also want to demonstrate that I can design and build a multi-tier microservice architecture in a full-stack project. If the architecture seems a little overblown for a holiday management tool, that's deliberate.

## Project status

Infrastructure release 1 runs PostgreSQL 17.12 and Keycloak 26.8.2. The Away Days UIs, Spring services, and application setup JAR are planned for later releases.

## Local installation

Use macOS or Linux with Python 3.8 or newer, a local Docker Engine running Linux containers, and Docker Compose 2.20 or newer. The operator needs access to the Docker socket and an installation directory writable by that account and accessible to Docker. On Docker Desktop, use a shared host path. Install `age` and `age-keygen` for encrypted backups and recovery.

From the repository root, create a private, empty directory outside the checkout and install the stack:

```bash
instance="$HOME/away-days-instance"
mkdir -m 700 "$instance"
./bin/away-days install "$instance"
```

Installation waits for PostgreSQL, provisions Keycloak's database and login, starts Keycloak, and verifies the setup account against the Admin API. The final message names both ready services and the issuer. To check the identity endpoint directly:

```bash
curl --fail --silent --show-error --noproxy '*' \
  --resolve away-days.test:8080:127.0.0.1 \
  http://away-days.test:8080/realms/master/.well-known/openid-configuration
```

For browser access, map `away-days.test` to `127.0.0.1` in the host's DNS or hosts file. Compose supplies the same name on its internal network. Only Keycloak's HTTP port is published, on loopback. The initial issuer is `http://away-days.test:8080/realms/master`.

### Configuration and access

To customize first installation, copy [.env.example](bin/containers/.env.example) to a local file, edit it, and pass its path as the third argument, for example `./bin/away-days install "$instance" "$HOME/away-days.env"`. The template documents the hostname, port, and optional credential file paths. Supply one nonempty, single-line UTF-8 value per credential file. The tool copies supplied values on first use and generates the others. Subsequent runs reuse the installed copies.

| Installation directory | Contents |
| --- | --- |
| `config/` | Installed settings in `.env`, the infrastructure release and image versions, and the PostgreSQL system identifier. |
| `secrets/` | Plaintext credential files. The directory is created with mode `0700` and each file with mode `0600`. Run the tool under the same operator account. Each container receives only its required secret files, mounted read-only. |
| `postgres/` | Host bind mount for all application and identity records. Docker volume cleanup leaves this directory in place. |

Keycloak stores its identity data in PostgreSQL. At installation, a temporary Keycloak service account establishes the `away-days-setup` confidential client in the master realm. The installer verifies that the client can use the Admin API with the `create-realm` role, then deletes the temporary client. The setup client secret is in `secrets/setup-client-secret`. This milestone provides service-account access for future provisioning. The application setup JAR will create the Away Days realm and the first human administrator.

### Everyday commands

| Command | Behavior |
| --- | --- |
| `./bin/away-days install "$instance"` | Install, resume an interrupted install, or reinstall the same release from a fresh checkout. |
| `./bin/away-days stop "$instance"` | Stop both services and keep their containers and data. |
| `./bin/away-days start "$instance"` | Start an installed release and wait for readiness. |
| `./bin/away-days uninstall "$instance"` | Preview the project, containers, and networks. Type the displayed project name to confirm. The entire installation directory and backups survive. |
| `./bin/away-days migrate "$instance"` | Report the installed and target versions. Release 1 has no earlier supported release to migrate. |

To reinstall after uninstall, check out the matching release and run `install` with the same directory. The tool checks the PostgreSQL major version and system identifier before provisioning. If credentials or database files are missing, recover the original files from backup. Editing a password file alone does not rotate a database credential.

### Backup and restore

A backup briefly stops the services, streams the whole installation's configuration, credentials, and database into an encrypted archive, and returns previously running services to operation. Choose a new archive path outside the installation. Keep an independent copy and store the decryption identity securely.

```bash
# Create the backup identity once.
age-keygen -o "$HOME/away-days-backup.key"
recipient=$(age-keygen -y "$HOME/away-days-backup.key")
./bin/away-days backup "$instance" "$HOME/away-days-release1.tar.age" "$recipient"
```

Restore a trusted archive into a new, empty directory with the matching release, architecture, and compatible PostgreSQL runtime. Extract as the operator who will run the restored services. Proceed with installation only after decryption and extraction succeed.

```bash
set -o pipefail
restored="$HOME/away-days-restored"
mkdir -m 700 "$restored" &&
  age --decrypt -i "$HOME/away-days-backup.key" "$HOME/away-days-release1.tar.age" |
  tar -xf - -C "$restored"
```

For disaster recovery, retain the original issuer and stop any other instance using its port. For a side-by-side restore exercise, edit `KEYCLOAK_PORT` in the restored `config/.env` to a free port, for example `8081`. The new installation path selects a separate Compose project. Run `./bin/away-days install "$restored"` and verify discovery and a known Keycloak account or client.

## License

Away Days is licensed under the [Apache License 2.0](LICENSE).
