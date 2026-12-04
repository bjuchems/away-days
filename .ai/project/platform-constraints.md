# Platform constraints

## User interfaces

The Admin UI and Holiday UI are separate Angular applications written in TypeScript. Each deploys on its own Node.js instance. Use mutually compatible Angular and Node.js LTS releases. [Angular version compatibility](https://angular.dev/reference/versions)

The Admin UI manages tenants and bank holiday templates. The Holiday UI serves employees and managers, with the Holiday Request Service as its primary API. The Admin UI calls the Spring User Management API to manage tenants. The Holiday UI calls the same API when a manager adds an employee. Node.js hosts the UIs. The Spring services handle employee provisioning, membership checks, and authorization for application operations.

## Backend services

Away Days uses a multi-tier microservice architecture. Services communicate over REST. The default stack for project-owned backend services is Java on an Azul JDK 25 runtime, Project Lombok, and Spring Boot 4.2.0. Each Spring Boot service that needs persistence uses its own PostgreSQL database. [Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html)

| Component | Responsibility |
| --- | --- |
| Away-Days-General-Data-Service | On-demand, standalone Java JAR that runs without Spring Boot. It creates the initial administrator and provisions OAuth clients on first installation. It also runs data migrations when needed, then exits. All operations must be idempotent, including on a second installation run. |
| Away-Days-User-Management-Service | Spring API for tenant, employee, and privilege management. It provisions employee accounts in Keycloak, enforces exactly one tenant per user, and owns manager–subordinate relationships. It checks the acting manager's privilege and tenant when adding a subordinate. |
| Away-Days-Holiday-Template-Service | Manages bank holiday templates and their tenant assignments, enforces non-overlapping validity periods per tenant, and makes templates and assignments available to other services. |
| Away-Days-Holiday-Request-Service | Manages employee leave requests and approval decisions. Provides the leave history, current-year balance, and approved leave used by the Holiday UI. |
| Away-Days-Reporting-Service | Periodically emails each tenant's configured managers the one-year approved-leave spreadsheet defined in the [domain notes](domain-notes.md#outage-export). |

## Authentication and authorization

- Keycloak authenticates users for both UIs with a username and password and issues access tokens for users and service accounts.
- Every access token must be a Keycloak-issued, digitally signed JSON Web Token (JWT), including tokens obtained with the client credentials grant. Each receiving API validates the signature against the issuing realm's published keys and checks the expected issuer, audience, and expiration. [Keycloak access token validation](https://www.keycloak.org/securing-apps/oidc-layers)
- All application REST requests require authentication, including calls between services. Each receiving service enforces authorization for the requested operation. The Holiday Request Service checks the manager's privilege and relationship to the employee when processing leave on the employee's behalf.
- The Admin UI and Holiday UI are public OAuth clients. Every call from either UI to a Spring API uses the signed-in user's access token. [Keycloak browser client guidance](https://www.keycloak.org/securing-apps/javascript-adapter)
- First installation registers the OAuth clients in Keycloak. Only backend services and the setup JAR use the client credentials grant to obtain access tokens when acting on their own behalf. A backend service acting on behalf of a user can forward the user's access token when it is valid for the receiving API.

## Deployment and operations

Each project-owned service has a Dockerfile. Docker Compose deploys Keycloak and the rest of the stack with their configuration on one Docker host. The project will provide tools for first installation, migration, backup, and removal.
