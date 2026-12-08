# Platform constraints

## Product versioning

Away Days starts at `0.1.0`. The installer, UIs, and Java services share one product version. The root [VERSION](../../VERSION) file is its source of truth and contains `MAJOR.MINOR.PATCH`. Dependency versions follow their upstream releases.

During `0.x`, increment the patch for compatible fixes and the minor for features or breaking changes. Describe breaking changes in the release notes. Reserve `1.0.0` for the first supported production release with a documented upgrade path. From `1.0.0`, breaking changes to documented APIs, CLI commands, or configuration increment the major, compatible features increment the minor, and compatible fixes increment the patch. [Semantic Versioning](https://semver.org/spec/v2.0.0.html)

Release a tested commit with an immutable Git tag of the form `vMAJOR.MINOR.PATCH` matching `VERSION`. Finishing an iteration and issuing a release are independent decisions. A clean release build uses the product version. Development build identifiers append `-dev.g<commit>` and append `.dirty` for local changes. Sources without Git metadata use `-dev`. Embed the build identifier in the application artifacts and label and tag the installer-built application images with it.

The installer records the product version in `config/product-version` when installation or upgrade succeeds. The existing integer in `config/release` identifies the installation format and governs format migrations. Each service’s Liquibase history tracks its database migrations independently.

## User interfaces

All user interfaces follow the [domain constraints for interface languages](domain-constraints.md#interface-languages).

The Admin UI and Holiday UI are separate Angular applications written in TypeScript. Each deploys on its own Node.js instance. Use mutually compatible Angular and Node.js LTS releases. [Angular version compatibility](https://angular.dev/reference/versions)

The Admin UI manages tenants and bank holiday templates. The Holiday UI serves employees and managers, with the Holiday Request Service as its primary API. The Admin UI calls the Spring User Management API to manage tenants. The Holiday UI calls the same API when a manager adds an employee. Node.js hosts the UIs. The Spring services handle employee provisioning, membership checks, and authorization for application operations.

Implement browser end-to-end (E2E) tests with Playwright Test and TypeScript.

Deployable applications live under `modules/`. Java services use their full kebab-case name for the directory, Gradle project and Spring application name, and the same name without hyphens for the package under `org.awaydays`.

## Backend services

Build and test Java services with the repository's Gradle Wrapper. Each service must be buildable individually from the root build.

Enable virtual threads in every Java service with `spring.threads.virtual.enabled=true`. Database integration tests must run against PostgreSQL using Testcontainers.

Away Days uses a multi-tier microservice architecture. Services communicate over REST. The default stack for project-owned backend services is Java on an Azul JDK 25 runtime, Project Lombok, and Spring Boot 4.2.0. Each Spring Boot service that needs persistence uses its own PostgreSQL database. [Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html)

| Component | Responsibility |
| --- | --- |
| Away-Days-General-Data-Service | One-shot, non-web Spring Boot service. Its setup service runs ordered steps at startup, provisioning OAuth clients first and then the initial administrator through User Management. It also runs data migrations when needed, then exits. All operations must be idempotent, including on a second installation run. |
| Away-Days-User-Management-Service | Spring API for tenant, employee, and privilege management. It provisions employee accounts in Keycloak, enforces exactly one tenant per user, and owns manager–subordinate relationships. It checks the acting manager's privilege and tenant when adding a subordinate. |
| Away-Days-Holiday-Template-Service | Manages bank holiday templates and their tenant assignments, enforces non-overlapping validity periods per tenant, and makes templates and assignments available to other services. |
| Away-Days-Holiday-Request-Service | Manages employee leave requests and approval decisions. Provides the leave history, current-year balance, and approved leave used by the Holiday UI. |
| Away-Days-Reporting-Service | Periodically emails each tenant's configured managers the one-year approved-leave spreadsheet defined in the [domain notes](domain-notes.md#outage-export). |

Project-owned persistent objects use UUID primary keys.

## Observability

Propagate W3C Trace Context across service calls and include trace IDs in logs. Spring Boot services use Micrometer Tracing with the OpenTelemetry bridge and log each business operation at INFO, including successful operations. The Angular Admin UI uses the OpenTelemetry web SDK to start a span and inject trace context into each application API request. [OpenTelemetry browser SDK](https://opentelemetry.io/docs/languages/js/getting-started/browser/)

## Authentication and authorization

- Access to the Admin UI and management API requires a current SYSTEM_ADMINISTRATOR assignment. First-install provisioning uses a dedicated service identity and dedicated endpoints.
- Keycloak authenticates users for both UIs with a username and password and issues access tokens for users and service accounts.
- Keycloak enforces a 10–128 character password policy for the Away Days realm. Allow spaces, accented letters, lowercase passphrases and pasting. Use incident-driven password changes and no scheduled expiry. Operators can independently configure the local password blocklist and current-password reuse check.
- New installations enable the bundled, filtered ignis-100K blocklist by default. Operators may replace it or disable checking. Upgrades preserve the installation's list and effective setting.
- Every access token must be a Keycloak-issued, digitally signed JSON Web Token (JWT), including tokens obtained with the client credentials grant. Each receiving API validates the signature against the issuing realm's published keys and checks the expected issuer, audience, and expiration. [Keycloak access token validation](https://www.keycloak.org/securing-apps/oidc-layers)
- All application REST requests require authentication, including calls between services. Each receiving service enforces authorization for the requested operation. The Holiday Request Service checks the manager's privilege and relationship to the employee when processing leave on the employee's behalf.
- The Admin UI and Holiday UI are public OAuth clients. Every call from either UI to a Spring API uses the signed-in user's access token. [Keycloak browser client guidance](https://www.keycloak.org/securing-apps/javascript-adapter)
- First installation registers the OAuth clients in Keycloak. Only backend services, including the General Data Service, use the client credentials grant to obtain access tokens when acting on their own behalf. A backend service acting on behalf of a user can forward the user's access token when it is valid for the receiving API.

## Deployment and operations

Each project-owned service has a Dockerfile. Docker Compose deploys Keycloak and the rest of the stack with their configuration on one Docker host. The project will provide tools for first installation, migration, backup, and removal.
