# Conventions Java / Spring Boot

## Structure
- One package per business module: `entity`, `dto`, `repository`, `service`, `controller` classes live together.
- Controllers only handle HTTP: validation (`@Valid`), status codes, mapping to services.
- Services hold business logic and transactions (`@Transactional`, `readOnly = true` for reads).
- Repositories extend `JpaRepository`; no business logic in repositories.

## Naming
- Classes in PascalCase, methods and fields in camelCase, constants in UPPER_SNAKE_CASE.
- DTO suffixes: `CreateRequest`, `UpdateRequest`, `Response`.
- REST resources are plural kebab-case nouns: `/api/leave-requests`.

## API rules
- Never return JPA entities directly: map them to response DTOs.
- Validate every input with Bean Validation (`@NotBlank`, `@Size`, `@Email`, `@NotNull`).
- Errors use one JSON format: timestamp, status, message, fieldErrors.
- 201 on creation, 204 on deletion, 404 for unknown ids, 409 for constraint violations.

## Persistence
- The schema is managed by Flyway migrations, never by `ddl-auto=update` in production.
- Dates are stored in UTC. Monetary amounts use `BigDecimal` / `NUMERIC(19,2)`.
