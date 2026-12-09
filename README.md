# Away Days

Away Days is an employee holiday management project for small businesses. It aims to give employees a place to request time off and managers a clear view of who's away when.

## Motivation

My wife runs a doctor's practice and needs a tool to manage holidays for her employees. That seemed like the perfect starting point for a personal coding project.

I'm using Away Days to test my ability to guide AI coding agents through the development of a full-stack application. I expect most, if not all, of the code in this repository to be AI-generated.

I also want to demonstrate that I can design and build a multi-tier microservice architecture in a full-stack project. If the architecture seems a little overblown for a holiday management tool, that's deliberate.

## Project status

Away Days starts at product version `0.1.0`. It includes the Angular Admin UI, Spring User Management API, one-shot Spring Boot General Data Service, PostgreSQL 17.12, and Keycloak 26.8.2. System and tenant administrators can sign in and edit their account.

The applications live in `modules/admin-ui`, `modules/general-data-service`, and `modules/user-management-service`. To update an installation from the previous directory layout, rerun `install` with its existing installation directory. The installer replaces the previous User Management container and reuses the database and credentials.

Run `./bin/away-days version` to see the checkout’s product version and build identifier. Supply the installation directory to see the installed product version and format as well. This works with Docker stopped. Older installations report the product version as `not recorded` until the next successful `install`. An existing format-2 installation can adopt `0.1.0` in place.

The Java JARs carry the build identifier in their `Implementation-Version` manifest entry. The running Admin UI serves the product version and build identifier at `/version.json`. Release tags, development identifiers, and compatibility rules are documented in the [platform constraints](.ai/project/platform-constraints.md#product-versioning).

To cut a release, commit the intended `VERSION`, run the Gradle build and Playwright suite on that commit, and tag it once those checks pass. For the first release, the tag command is `git tag -a v0.1.0 -m "Away Days 0.1.0"`. On a clean tagged checkout, `./bin/away-days version` reports `0.1.0` for both the product and the build.

## Building the Java services

With JDK 25, Python 3, and Docker available, run `./gradlew build` from the repository root to test and package both services. Native Java and Admin UI builds use Python and, in a Git checkout, Git to identify the build. The User Management integration tests use Testcontainers to start a disposable PostgreSQL database and apply the service's Liquibase migrations. The wrapper downloads the pinned Gradle distribution on first use and caches it locally. On Windows, use `gradlew.bat`.

To build a single service, run `./gradlew :general-data-service:build` or `./gradlew :user-management-service:build`. The executable Spring Boot JARs are written to each module's `build/libs/` directory. Docker builds use the repository root as the build context. The service images use the same wrapper and supply their own JDK.

## Local installation

Use macOS or Linux with Python 3.8 or newer, a local Docker Engine running Linux containers, and Docker Compose 2.20 or newer. The operator needs access to the Docker socket and an installation directory writable by that account and accessible to Docker. On Docker Desktop, use a shared host path. Install `age` and `age-keygen` for encrypted backups and recovery.

From the repository root, create a private, empty directory outside the checkout and install the stack:

```bash
instance="$HOME/away-days-instance"
mkdir -m 700 "$instance"
./bin/away-days install "$instance"
```

The installer builds the application images, creates the Away Days realm and OAuth clients, then provisions the `SYSTEM` tenant and initial human account through User Management.

Before opening the Admin UI, make sure your browser can resolve the Keycloak hostname. Compose provides `away-days.test` inside the containers. For the default local installation, add this line to `/etc/hosts` on your Mac or Linux machine if you have no DNS entry for it (use `sudoedit /etc/hosts`):

```text
127.0.0.1 away-days.test
```

If you set a custom `KEYCLOAK_HOST`, use that name instead. Check the same address the browser will use:

```bash
curl --fail --silent --show-error --noproxy '*' \
  http://away-days.test:8080/realms/away-days/.well-known/openid-configuration
```

Open [My account](http://localhost:4200/account) and log in as `Administrator` with the temporary password in `$instance/secrets/administrator/administrator-password`. For an overridden username the setup job reports the corresponding credential filename. Keycloak asks the newly created administrator to choose a personal password before opening the account page. Use that personal password for subsequent sign-ins, including after reinstalling into the same directory.

On first use, the Admin UI and Keycloak sign-in and password forms use the first German or English entry in your browser’s language preferences. If neither language is available, they open in German. Use **Deutsch** or **English** in the Admin UI header, or the language menu on either Keycloak form, to switch. Switching in the Admin UI preserves unsaved edits and remembers your choice in that browser. For an existing installation, run `./bin/away-days install "$instance"` from the updated checkout to rebuild the Admin UI and apply the realm settings.

The UI and Keycloak publish loopback ports. Node.js serves the Angular UI and forwards its authenticated API calls to the internal Spring service. Each management request checks the signed-in user’s current privileges and tenant.

### Configuration and access

To customize first installation, copy [.env.example](bin/containers/.env.example) to a local file, edit it, and pass its path as the third argument, for example `./bin/away-days install "$instance" "$HOME/away-days.env"`. The template documents the Keycloak address, `ADMIN_UI_PORT`, `ADMIN_USERNAME`, and optional credential file paths. Supply one nonempty, single-line UTF-8 value per credential file. The tool copies supplied values on first use and generates the others. Subsequent runs reuse the installed copies.

| Installation directory | Contents |
| --- | --- |
| `config/` | Installed settings in `.env`, the product version in `product-version`, the integer installation format in `release`, the infrastructure images, and the PostgreSQL system identifier. |
| `secrets/` | Plaintext credential files. The directory is created with mode `0700` and each file with mode `0600`. Run the tool under the same operator account. Service credentials are mounted read-only. The setup job also writes generated human credentials under `secrets/administrator/`. |
| `postgres/` | Host bind mount for all application and identity records. Docker volume cleanup leaves this directory in place. |

Keycloak stores its identity data in PostgreSQL. At installation, a temporary Keycloak service account establishes the `away-days-setup` confidential client in the master realm. The installer verifies that the client can use the Admin API with the `create-realm` role, then deletes the temporary client. The setup client secret is in `secrets/setup-client-secret`. The General Data Service uses that setup client to register application clients in the Away Days realm. Its realm-local service identity can call only the dedicated bootstrap routes in User Management. User Management owns account and tenant records in its own PostgreSQL database and provisions login identities in Keycloak.

### Passwords

On **My account**, choose **Change password** to open Keycloak's password form. It accepts 10–128 characters, including spaces and accented letters. Four unrelated words separated by spaces make an easy-to-type passphrase. Paste and password managers are supported. Keycloak imposes no character-class requirements or scheduled expiry.

Provisioning manages the Away Days realm's password policy from the installation's `config/.env`. Use these settings for persistent changes.

| Setting | Default | Effect |
| --- | --- | --- |
| `PASSWORD_PREVENT_REUSE` | `true` | Keycloak rejects the current password as its replacement. |
| `PASSWORD_BLOCKLIST_ENABLED` | `true` for new installations | Keycloak checks `config/password-blacklists/blocked-passwords.txt` locally and ignores case. Set to `false` to disable the check. |

The installer ships 9,084 distinct entries from Ata Hakçıl's `ignis-100K`. The snapshot retains entries that meet the 10–128 character policy, lowercases them, removes duplicates and sorts them. A fresh installation copies the list and its MIT license into `config/password-blacklists/`, which is included in backups. [Pinned upstream list](https://github.com/ignis-sec/Pwdb-Public/blob/9b53917431ed5cd57cd6cbec8c3a19cf9a5cd8dd/wordlists/ignis-100K.txt) · [Bundled MIT license](bin/containers/password-blacklists/LICENSE.ignis-100K)

To supply your own list on first install, put `password-blacklists/blocked-passwords.txt` beside your supplied settings file. To replace the installed list later, atomically replace `$instance/config/password-blacklists/blocked-passwords.txt` with a UTF-8 file containing one entry per line and Unix line endings. To disable or re-enable checking, edit `$instance/config/.env` and run `./bin/away-days provision "$instance"`. [Keycloak password policies](https://www.keycloak.org/docs/latest/server_admin/index.html#password-policies)

Reinstalls and upgrades preserve the installed list and setting. Older installations with no `PASSWORD_BLOCKLIST_ENABLED` setting keep their previous disabled default. To opt one in, copy the bundled `blocked-passwords.txt` and `LICENSE.ignis-100K` from `bin/containers/password-blacklists/` into its `config/password-blacklists/`, set the flag to `true`, and run `provision`. When upgrading from a checkout that predates blocklist support, run `./bin/away-days install "$instance"` once to update the images and mount.

If an account's password is compromised, an authorized Keycloak administrator should revoke its sessions and reset its credential to a temporary password. Deliver it to the verified account owner through a trusted channel. Keycloak then requires a new password at the next login.

### Everyday commands

| Command | Behavior |
| --- | --- |
| `./bin/away-days version "$instance"` | Show the checkout and installed product versions and the installed format. |
| `./bin/away-days install "$instance"` | Install, resume an interrupted install, or reinstall the same release from a fresh checkout. |
| `./bin/away-days provision "$instance"` | Run the Spring Boot setup service against the running release. It provisions OAuth clients, then the administrator, and exits. Repeated runs preserve existing accounts and credentials and report a conflicting account for operator review. |
| `./bin/away-days stop "$instance"` | Stop the services and keep their containers and data. |
| `./bin/away-days start "$instance"` | Start an installed release and wait for readiness. |
| `./bin/away-days uninstall "$instance"` | Preview the project, containers, and networks. Type the displayed project name to confirm. The entire installation directory and backups survive. |
| `./bin/away-days migrate "$instance"` | Upgrade installation format 1 in place, preserving Keycloak and PostgreSQL data, or report that format 2 is current. |

To reinstall after uninstall, check out the matching release and run `install` with the same directory. The tool checks the PostgreSQL major version and system identifier before provisioning. If credentials or database files are missing, recover the original files from backup. Editing a password file alone does not rotate a database credential.

### Backup and restore

A backup briefly stops the services, streams the whole installation's configuration, credentials, and database into an encrypted archive, and returns previously running services to operation. Choose a new archive path outside the installation. Keep an independent copy and store the decryption identity securely.

```bash
# Create the backup identity once.
age-keygen -o "$HOME/away-days-backup.key"
recipient=$(age-keygen -y "$HOME/away-days-backup.key")
./bin/away-days backup "$instance" "$HOME/away-days-backup.tar.age" "$recipient"
```

Restore a trusted archive into a new, empty directory with the matching release, architecture, and compatible PostgreSQL runtime. Extract as the operator who will run the restored services. Proceed with installation only after decryption and extraction succeed.

```bash
set -o pipefail
restored="$HOME/away-days-restored"
mkdir -m 700 "$restored" &&
  age --decrypt -i "$HOME/away-days-backup.key" "$HOME/away-days-backup.tar.age" |
  tar -xf - -C "$restored"
```

For disaster recovery, retain the original issuer and stop any other instance using its port. For a side-by-side restore exercise, set both `KEYCLOAK_PORT` and `ADMIN_UI_PORT` in the restored `config/.env` to free ports. The new installation path selects a separate Compose project. Run `./bin/away-days install "$restored"` and verify discovery and a known Keycloak account or client.

## User Management API

The UI forwards `/api` calls to User Management. Send an administrator’s Away Days access token with the `user-management` audience. `GET /api/me` returns the current account with its assigned roles and effective privileges. The `/api/accounts` and `/api/tenants` collections support GET and POST. Individual resources support GET, PUT, and DELETE by UUID. Tenant writes take a `name`. Account creation takes a `profile` object and an initial `password`. Account updates take the profile directly. The profile includes username, optional first name, last name, email, job title and notes, a roles array, and one tenant UUID. Tenant administrators can list and manage accounts in their own tenant and edit its settings. System administrators manage tenants globally and have exclusive control of system administrator accounts. Role changes take effect on the next management request. The API protects the `SYSTEM` tenant and rejects deletion of tenants that still have members.

## Browser end-to-end tests

The Playwright suite uses Chromium and a fresh disposable installation for each run. It checks language detection and switching, replaces the initial administrator's temporary password in Keycloak, and verifies that a saved job title survives a reload.

From the repository root, install the test dependencies and browser:

```bash
cd e2e
npm ci
npx playwright install chromium
```

From `e2e/`, create a fresh installation for the test:

```bash
test_instance=$(mktemp -d "$HOME/away-days-e2e.XXXXXXXX")
../bin/away-days install "$test_instance"
```

For the default installation, run:

```bash
export E2E_ADMIN_ACCOUNT_URL=http://localhost:4200/account
export E2E_ADMIN_PASSWORD_FILE="$test_instance/secrets/administrator/administrator-password"
```

The test defaults to username `Administrator` and Keycloak URL `http://away-days.test:8080`. Set `E2E_ADMIN_USERNAME` and `E2E_KEYCLOAK_URL` if the installation overrides them.

Run `npm test`, then use `../bin/away-days uninstall "$test_instance"` to remove the test containers. Use `npm run typecheck` and `npm test -- --list` to verify the suite independently of the running stack.

## License

Away Days is licensed under the [Apache License 2.0](LICENSE).
