# Initial project configuration

In this iteration we will add the primary goals and technical structure of this project. The results will be added to the stub files of the .ai setup. Additional files and folders may be created.

This is an iteration only for preparation purposes. No actual code project will be generated in this iteration. This will be done in a later step.

The proposals in this iteration are a starting point for discussion. As we discuss the project’s goals and technical approach, we may revise those proposals. We will record the decisions we reach in `domain-notes.md` or `platform-constraints.md`, as appropriate.

# Service Goals
This service aims to be an employee holiday management system for small businesses.

Each tenant represents one small business. Each user belongs to exactly one tenant.

Employees can request leave, check their remaining leave balance for the year, and view the status and history of their requests.

Registered managers will be able to grant or deny holiday requests. They also will be able to manage holiday requests for their subordinates (e.g. in case when they are not able to use internet based services). They also can manage their own holidays (i.e.: they also are "users").

We will implement a RBAC for this service; roles and privileges will be discussed in later iterations.

An administrator can manage bank holidays for future years in the system, using templates based on local customs.

The service will aim for the best and most simple user experience from the UI and workflow perspective.

For the first implementation, all users can see all granted holidays of everyone. This will help for their own holiday planning.

In addition to the UI, the service will export all holidays and users in a generic form and mail it to the managers. This will help on service outages.


# Platform Constraints

This project will be implemented using a multi tier microservice architecture. Services will communicate using REST interfaces.

## User Interfaces
All user interfaces will be coded in Angular using TypeScript as coding language. Each user interface will use a NodeJS instance for deployment.
Versions: use LTS versions for both Angular and NodeJS versions.

### Admin-UI
This UI can be used by an admin to
- manage Tenants
- manage holiday templates

### Holiday-UI
This is the general holiday management UI both managers and users of  a tenant will use.
Here Users can manage their own holiday requests. Managers - according to their role - can grant or deny requests and manage subordinate users.

## Backend
Unless otherwise noted: all backend services
- coded in Java
- using JDK version 25 with the Azul JVM
- using the Lombok extension
- using the Spring Boot Framework in Version 4.2.0

### Away-Days-General-Data-Service
This service will create initial data for the whole stack, like OAuth Client Credentials for every module and an Admin User.
This service runs on demand without Spring Boot. The standalone JAR performs initial setup, migrates data when needed, and exits. All operations must be idempotent.

### Away-Days-User-Management-Service
This service will need to provide all security and tenant / user / privilege management.
Here the implementation is not decided yet. Discuss:
- should this service be an own Spring Service implementing Spring OAuth 2.0 Resource server?
- or should we use an existing system that can manage RBAC with OAuth with our constraints - like having tenants. Can Keycloak do this?
- or even a combination of an own Spring service as user management wrapper backed with another OAuth service

### Away-Days-Holiday-Template-Service
Managing holidays vary from country to country, and even there from state to state. An Admin uses this service to manage holiday templates. 
A holiday template is additionally always time restricted - usually it is valid for a whole year from 01.01. - 31.12.
Any tenant can be assigned multiple holiday templates - but their time restrictions may not overlap.
Any other service may request holiday templates and tenant associations from this service.

### Away-Days-Holiday-Request-Service
This service provides the core functionality of the system - the management of holiday requests.
This is the service the Holiday UI mostly will interact with.

### Away-Days-Reporting-Service
This service will run jobs periodically to do full exports of the current holiday status of a tenant and mail the result to configured managers.


### Persistence
Each Spring Boot service that needs persistence uses its own PostgreSQL database.


## Security
- all modules must use authentication for all REST requests
- every REST request within our own services MUST be authenticated. Every service may use Roles to constraint access to every function as it sees fit.
- once there is an authenticated request within any service, if this service decides to make a REST request to another service, it may decide to use the provided authentication token or its own client credential token.
- each module must get a OAuth client credentials token from the User Management Service. These credentials must be created on first project installation
- each user - regardless of roles - must be able to simply login on one of the UIs by Username / Password. No fancy stuff like passkey, 2FA / MFA or anything like that. The User Management Service must be able to provide that.


## Orchestration
Each service will be packed into a Docker file.
The complete cluster will be able to be deployed on a Docker instance by using a Docker Compose file that contains all services and configuration.
The project will contain additional setup and cleanup tools for
- first installation
- migration
- backup
- removal
