# Infrastructure and Tooling

## Objective and proposed scope

Give an operator one Bash command-line tool to manage an Away Days installation on a single Docker host. It must run on Linux and on the Bash shipped with macOS. Docker Engine access and the `docker compose` plugin are prerequisites.

The first proposed milestone is a working lifecycle for PostgreSQL and Keycloak. The application images do not yet exist. Use the same commands as the stack grows, and report which components the installed release contains. A missing image or failed dependency declared by that release is an error. Full-stack acceptance comes when the real setup JAR, four Spring services, and two Angular UIs are available. [Project platform constraints](../project/platform-constraints.md)

## Operator commands

| Command | Expected result |
| --- | --- |
| `install` | On first use, prepare configuration and credentials, initialize storage, and start the release. Repeating the same release reuses data and credentials and completes interrupted setup. Direct an existing installation on an older release to `migrate`. Report success once required jobs have succeeded and the long-running services are ready. |
| `start` | Start an installed release with its existing configuration, data, and credentials. If installation is incomplete or a migration is required, identify the appropriate command and stop. |
| `stop` | Stop the project's services. Keep its databases, configuration, and credentials so the same installation can restart. |
| `uninstall` | Preview the target and obtain explicit confirmation to remove the project's containers and networks. Retain the entire installation directory for reinstall. Cancellation leaves the installation intact. |
| `backup` | Produce a restorable backup of the installation, including the Keycloak database and each application database. Keep backups outside the uninstall scope. |
| `migrate` | Apply an explicit release upgrade to an existing installation. Report the installed and target versions, check for a usable pre-upgrade backup, and record success after all required steps finish. |

Include backup and a documented restore procedure in the infrastructure milestone. Deliver the first migration with the first release that changes persisted state. The annual leave spreadsheet serves managers during outages. An installation backup must also recover identity and application state.

## Configuration and credentials

- The operator supplies one absolute installation directory to the tool, for example `/var/data/away-days`. A fresh installation starts with an existing, empty directory. The tool creates `config/`, `secrets/`, and `postgres/`. On a repeat run, recognize a completed or interrupted installation before changing anything.
- Commit a documented `.env.example` with non-sensitive defaults and blank installation-specific values where appropriate. Create `config/.env` from it only if absent. Keep local settings and credentials out of Git. Treat configuration as data. Avoid executing its contents as shell code.
- Before creating Docker resources, check access to the intended Docker context, Compose compatibility, the project name, ports, storage, and all required settings and user-supplied files. Report validation errors together by setting name. Pin the PostgreSQL and Keycloak image versions and document the supported Compose version.
- Validate settings for the components the release includes. For example, the Reporting Service needs mail delivery configuration when it ships. The PostgreSQL and Keycloak milestone can run before that configuration exists.
- Use one PostgreSQL server. Give Keycloak its own database and login, and give each Spring service that persists data its own database and login. Reserve database administration credentials for installation and maintenance. Schema changes for project services follow their versioned Liquibase changelogs.
- Accept operator-supplied password files. On fresh installation, generate each missing tool-managed credential once with a cryptographically secure generator. Store each as a separate plaintext file in `secrets/`. Create the directory with mode `0700` and files with mode `0600`. Grant read access to the consuming container user where needed and mount only its required files read-only. Keep secret values out of Git, logs, command arguments, and rendered configuration output. Encrypt recovery copies containing credentials. [Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/)
- Use `POSTGRES_PASSWORD_FILE` for the PostgreSQL bootstrap account and the data mount path documented for the pinned image. Select and verify a supported secret-loading mechanism for the pinned Keycloak image. If existing data needs a missing credential, stop and identify the file. Changing a password file alone does not rotate a database password. [PostgreSQL image documentation](https://github.com/docker-library/docs/blob/master/postgres/README.md)

## Persistent storage

PostgreSQL holds all durable application and identity records for this milestone. Derive its host path from the installation directory and bind-mount only the `postgres/` child at the data mount path for the pinned image. Use Compose long syntax with `type: bind` and `bind.create_host_path: false`. Before startup, verify that Docker can mount the child and PostgreSQL can use it. If an installed system's data directory is missing or empty, stop before PostgreSQL initializes a new cluster. The bind mount keeps the database outside the lifecycle of Docker-managed volumes. [Compose bind mount options](https://docs.docker.com/reference/compose-file/container-spec/#volumes)

**Keycloak can be recreated from its image and PostgreSQL.** Configure its database vendor as `postgres` and keep the default non-XA transaction mode. Realms, users, clients, roles, and persistent user sessions live in its PostgreSQL database. Keycloak uses memory for caches and in-progress logins, so a user midway through signing in may need to restart that login after container replacement. This setup needs no persistent Keycloak data directory. Enabling XA transactions would introduce recovery logs under `KEYCLOAK_HOME/data/transaction-logs` that need stable storage. Package any custom themes or providers in the versioned image and supply deployment-specific files such as TLS keys from protected configuration. [Keycloak caching and sessions](https://www.keycloak.org/server/caching) · [Keycloak database and XA recovery](https://www.keycloak.org/server/db) · [Keycloak container image](https://www.keycloak.org/server/containers)

## Installation order and ownership

1. **PostgreSQL.** On first installation, initialize the new `postgres/` child. On reinstall, verify the existing cluster and PostgreSQL major version against the pinned image before starting it. Stop on unrecognized contents or a version mismatch. Once PostgreSQL is ready, run a repeatable provisioning job to create any missing databases and roles and verify their logins. This job must also work against the retained cluster when a later release adds a service.
2. **Keycloak.** Start it against its own database and wait for readiness. Configure one issuer URL reachable from browsers and API containers. On a fresh database, Keycloak can create a temporary bootstrap service account at first startup. Use it to establish scoped, durable setup access, verify that access, then remove the temporary account. When adding the setup JAR to an existing Keycloak installation, use authorized setup credentials supplied for that installation. Keycloak only applies startup bootstrap settings when it creates its master realm. [Keycloak bootstrap administration](https://www.keycloak.org/server/bootstrap-admin-recovery)
3. **Away-Days-General-Data-Service.** Run the standalone Java setup JAR as a one-shot Compose job. It owns provisioning the Away Days realm, initial application administrator, and OAuth clients, and runs project data migrations when required. Repeated runs preserve existing users, clients, and credentials. Bash orchestrates the job. A separate realm importer would duplicate ownership and startup import skips existing realms. [Keycloak realm import behavior](https://www.keycloak.org/server/importExport)
4. **Application services and UIs.** Once setup succeeds, start User Management, Holiday Template, Holiday Request, Reporting, and the two UIs as their individual dependencies become ready. Use Compose health checks for long-running dependencies and successful exit for one-shot jobs. Bound readiness waits and name the failing service on timeout. [Compose startup ordering](https://docs.docker.com/compose/how-tos/startup-order/)

The Admin UI and Holiday UI are public clients hosted on Node.js. Both call Spring exclusively with the signed-in user's access token. Keycloak issues signed JWT access tokens for users and service accounts. Only the backend services and setup JAR use client credentials. The Spring User Management API owns employee provisioning, tenant membership, and manager relationships.

## Recovery and removal

- Show the Docker context, project, resources to be removed, and resolved host paths to be retained. Tool cleanup and uninstall must never empty, delete, or recreate the configured PostgreSQL directory. Preserve backups and both generated and operator-supplied recovery credentials. Serialize operations on the same storage so two installations cannot start PostgreSQL against one directory.
- Save the release and image versions, PostgreSQL system identifier, and settings (including the Keycloak issuer) in `config/`. Reinstall from a fresh checkout of the matching release by supplying the same installation directory. Reuse its settings and secrets, and compare the PostgreSQL system identifier with the saved value before provisioning. Stop if storage is empty or belongs to another installation. Document any operator-supplied secret files held elsewhere that must be available again.
- Keep independent backups for disk loss or corruption. Use a consistent database backup or a supported physical backup procedure. Verify restoration in a separate Compose project with its own ports and storage. [PostgreSQL filesystem backup requirements](https://www.postgresql.org/docs/current/backup-file.html)

## Operator documentation

Update the [root README](../../README.md) as part of this iteration. Include the prerequisites and a copyable macOS/Linux quick start that creates an empty installation directory and passes it to the shipped tool. Show which services should be ready after installation and how the operator can verify them. Cover the shipped lifecycle commands, the contents and permissions of the installation directory, what uninstall preserves, and how to reinstall or restore from an independent backup.

## Acceptance criteria

- Follow the root README from a fresh checkout on macOS and Linux, using an empty operator-created installation directory. Install, repeat the install, then stop and start. Verify that database contents and credentials survive and that the documented Keycloak issuer is reachable.
- Supply a nonexistent installation directory. Verify that installation fails before startup and leaves the path absent. On a valid installation, confirm the tool created all three child directories and that PostgreSQL bind-mounts only `postgres/`.
- In a disposable installation, create a Keycloak user and client, remove and recreate the containers, then reinstall from a fresh checkout using the retained folder. Verify the same user can sign in to the same realm and obtain a JWT for the existing client. Repeat with a deliberately empty replacement data directory and verify recovery refuses to initialize it.
- Interrupt installation after database provisioning. Retry and confirm it finishes without replacing credentials. With persisted data and a missing credential file, confirm the tool reports the file and leaves the data intact.
- Back up and restore into a separate project. Confirm a known Keycloak record survives. Preview and cancel uninstall, then confirm removal of the disposable project. Check that the original installation, backups, and operator-owned files survive.
- When the application images land, verify the setup JAR can run twice, a failed setup job prevents application startup, both UIs can call Spring with a user's JWT, and a backend can obtain and use its own service token.
