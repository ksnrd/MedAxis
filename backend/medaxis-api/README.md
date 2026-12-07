# MedAxis Java Backend

Monolithic REST API starter for MedAxis HIMS.

## Technology
- Java 17
- Spring Boot 3.5.6
- Maven
- Spring Web, Spring Data JPA, Hibernate
- Flyway database migrations
- PostgreSQL 16

## Project structure
```text
src/main/java/com/medaxis/
  MedAxisApplication.java
  common/health/HealthController.java
src/main/resources/application.yml
```

Keep future code grouped by business domain, such as patient, appointment, doctor, op, and audit. Each domain can have controller, service, repository, entity, and DTO packages.

## Prerequisites
- JDK 17
- Maven 3.9+
- Docker Desktop (recommended) or PostgreSQL 16

Check installations:
```bash
java -version
mvn -version
```

## Start PostgreSQL
Run from this directory:
```bash
docker compose up -d
docker compose ps
```
This starts a local database named medaxis with user medaxis. The default password is for local development only.

## Configure and run
The default application configuration connects to localhost:5432. Override with environment variables DB_URL, DB_USERNAME, DB_PASSWORD, and SERVER_PORT. Never commit real credentials.

Start the API:
```bash
mvn spring-boot:run
```

Build and test:
```bash
mvn clean verify
```

## Test endpoints
- GET http://localhost:8080/api/health
- GET http://localhost:8080/api/health/db

The database endpoint executes SELECT 1. A successful connection returns HTTP 200 with status UP. A connection failure returns HTTP 503 with status DOWN.

## Safety
- Hibernate ddl-auto is validate; it will not create, alter, or drop tables.
- This starter creates no patient tables and contains no patient data.
- Add reviewed SQL migrations before creating application tables.
- Authentication and authorization are not implemented yet. Do not expose this API publicly or use real patient data until security, role authorization, audit controls, and database access policies are implemented.
