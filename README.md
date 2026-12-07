# Away Days

Away Days is an employee holiday management project for small businesses. It aims to give employees a place to request time off and managers a clear view of who's away when.

## Motivation

My wife runs a doctor's practice and needs a tool to manage holidays for her employees. That seemed like the perfect starting point for a personal coding project.

I'm using Away Days to test my ability to guide AI coding agents through the development of a full-stack application. I expect most, if not all, of the code in this repository to be AI-generated.

I also want to demonstrate that I can design and build a multi-tier microservice architecture in a full-stack project. If the architecture seems a little overblown for a holiday management tool, that's deliberate.

## Project status

Away Days is in initial setup. The first deployment milestone is running PostgreSQL and Keycloak under Docker Compose on macOS and Linux.

The planned tooling takes one installation directory, for example `/var/data/away-days`. The operator creates that directory. On first install, the tool creates `config/` for settings, `secrets/` for credentials, and `postgres/` for the database files. Uninstall will preserve the directory so the operator can reinstall using the same data and credentials. This README will include the verified commands when the tooling ships.

## License

Away Days is licensed under the [Apache License 2.0](LICENSE).
