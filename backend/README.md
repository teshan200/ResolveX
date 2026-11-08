# ResolveX Backend

Java microservices behind a Spring Cloud Gateway, with one PostgreSQL database shared by all services (one schema per service). Identity is handled by Asgardeo (WSO2).

## Stack and versions

| Part | Choice |
|---|---|
| Java | 21 (Temurin) |
| Framework | Spring Boot 4.1.x, Maven |
| Database | PostgreSQL 16, Flyway migrations |
| Identity | Asgardeo (sign-in, Google login, tokens) |
| Gateway | Spring Cloud Gateway (matching Spring Cloud release for Spring Boot 4) |
| Later | Ballerina SLA workflows, WebSockets, Spring AI with TypeSafe, SMTP, PayHere sandbox |

Use the same Java and Spring Boot version in every service.

## Layout and ports

```
backend/
  docker-compose.yml        PostgreSQL for local development
  db/init/                  one SQL file per service: its schema and database user
  tenant-service/           registration, tenants, tenant users (port 8081)
  gateway/                  planned (port 8080)
```

Services use ports 8081 onward. The front ends will call the gateway on 8080.

## Run locally

Start Docker Desktop, then:

```bash
cd backend
docker compose up -d
cd tenant-service
mvn spring-boot:run
```

Check `http://localhost:8081/actuator/health`. It should report `UP`.

Run the tests (the database container must be running):

```bash
mvn verify
```

Stop the database with `docker compose stop`. `docker compose down -v` also deletes the data. Init scripts in `db/init/` run only when the data volume is created, so after adding one run `docker compose down -v` and start again.

## Database rules

- One database, `resolvex`. Each service owns one schema (for example `tenant`) and connects as its own user (`tenant_svc`) that can only use that schema.
- Each service runs its own Flyway migrations inside its own schema. Never edit a migration that has already run; add a new `V<n>__description.sql`.
- No queries or foreign keys across schemas. A service stores another service's id as a plain value and asks that service for details.
- Every tenant-owned table has a `tenant_id` column.
- The local passwords in `docker-compose.yml` and `application.yml` are for development only.
- Settings and secrets can be overridden with a `.env` file. Copy `backend/.env.example` (database container) and `backend/tenant-service/.env.example` (service) to `.env` next to it and edit. `.env` files are git-ignored; only the `.env.example` files are committed. Real secrets such as Asgardeo client secrets go only in `.env` or the environment, never in Git. The service user's password is created in `db/init/01-schemas.sql`, so change it there as well if you change `DB_PASSWORD`.

## Conventions

- **API:** `/api/v1/...`, JSON.
- **Errors:** every service returns the same shape, `{ "status", "message", "errors" }`, where `errors` maps field names to messages. Status codes: 400 validation, 401 not signed in, 403 not allowed, 404 not found, 409 conflict (for example a duplicate), 429 too many requests.
- **Validation:** done on the server, never trusted from the front end. Format rules in request objects, business rules in services, constraints in the database.
- **Tenant:** taken from the verified token (`tenant_id` claim), never from the request body or URL.
- **Roles:** `SUPER_ADMIN`, `TENANT_ADMIN`, `BRANCH_MANAGER`, `STAFF`.
- **Logging:** never log passwords, tokens or other secrets.
- **Packages:** `com.resolvex.<service>`, with `controller`, `service`, `repository`, request/response objects and `common`.
