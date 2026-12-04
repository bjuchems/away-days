# Platform constraints

## User interfaces

The Admin UI and Holiday UI are separate Angular applications written in TypeScript. Each deploys on its own Node.js instance. Use mutually compatible Angular and Node.js LTS releases. [Angular version compatibility](https://angular.dev/reference/versions)

The Admin UI manages tenants and bank holiday templates. The Holiday UI serves employees and managers, with the Holiday Request Service as its primary API.

## Backend services

Away Days uses a multi-tier microservice architecture. Services communicate over REST. The default stack for project-owned backend services is Java on an Azul JDK 25 runtime, Project Lombok, and Spring Boot 4.2.0. Each Spring Boot service that needs persistence uses its own PostgreSQL database. [Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html)

| Component | Responsibility |
| --- | --- |
| Away-Days-General-Data-Service | On-demand, standalone Java JAR that runs without Spring Boot. It creates the initial administrator and provisions OAuth clients on first installation. It also runs data migrations when needed, then exits. All operations must be idempotent, including on a second installation run. |
| Away-Days-User-Management-Service | Provides tenant, user, and privilege management and access to sign-in and token issuance. The choice of identity provider and the boundary of this service are open. |
| Away-Days-Holiday-Template-Service | Manages bank holiday templates and their tenant assignments, enforces non-overlapping validity periods per tenant, and makes templates and assignments available to other services. |
| Away-Days-Holiday-Request-Service | Manages employee leave requests and approval decisions. Provides the leave history, current-year balance, and approved leave used by the Holiday UI. |
| Away-Days-Reporting-Service | Periodically gathers a tenant's user and leave information and emails the export to that tenant's configured managers. |

## Authentication and authorization

- Users sign in to either UI with a username and password. The initial sign-in flow requires only those credentials.
- All application REST requests require authentication, including calls between services. Each receiving service enforces authorization for the requested operation.
- A service calling another service can forward the user's access token when it is valid for the receiving API, or obtain its own token using the OAuth client credentials grant when acting as itself.
- First installation provisions OAuth clients and credentials. Modules obtain their own client credentials tokens at runtime. For a UI module, any such grant must run on its Node.js server. An Angular application that signs in directly from the browser is a public client and uses the signed-in user's authorization. [Keycloak browser client guidance](https://www.keycloak.org/securing-apps/javascript-adapter)

### Identity design under discussion

The design must support username/password sign-in, service accounts, role-based access, and exactly one tenant per user. Three options are under consideration.

| Option | Consequence for Away Days |
| --- | --- |
| Project-owned Spring identity service | The project would own sign-in, token issuance, and user administration. Spring Security's authorization server issues tokens. Its resource server support lets APIs validate incoming tokens. [Spring Security OAuth 2.0 roles](https://docs.spring.io/spring-security/reference/servlet/oauth2/index.html) |
| Keycloak directly | Keycloak provides sign-in, roles, service accounts, and organizations. Its organization model permits multiple memberships, so provisioning would have to enforce the one-tenant rule across all membership changes. [Keycloak administration guide](https://www.keycloak.org/docs/latest/server_admin/#_managing_members_) |
| Keycloak with a Spring User Management API | Keycloak would handle sign-in and tokens. The application API would own tenant membership and manager relationships, giving both UIs one place to enforce the product's rules. This adds a service and requires an explicit owner for membership changes. |

## Deployment and operations

Each service has a Dockerfile. Docker Compose deploys the complete stack and its configuration on one Docker host. The project will provide tools for first installation, migration, backup, and removal.
