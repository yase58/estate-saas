---
name: backend-feature
description: Add a new backend feature module or endpoint in the Spring Boot app (package-by-feature under tr.com.yavuzduran) with DTO records, validation, tenant scoping and Testcontainers tests. Use when building REST endpoints, services or background jobs.
---

# Backend feature

## Layout

```
backend/src/main/java/tr/com/yavuzduran/<feature>/
  <Feature>Controller.java   REST, /api/<features>, only DTOs in/out
  <Feature>Service.java      business logic, @Transactional boundaries
  <Feature>Repository.java   Spring Data JPA
  <Feature>.java             entity (plain class, no Lombok)
  dto/                       records: Create<Feature>Request, Update<Feature>Request, <Feature>Response
backend/src/test/java/tr/com/yavuzduran/<feature>/
  <Feature>ControllerTest.java  or <Feature>ServiceTest.java (Testcontainers)
```

## Checklist

- [ ] Schema via the `db-migration` skill first.
- [ ] Entity has `tenantId` annotated with Hibernate `@TenantId`; never set it from request input.
- [ ] Controller methods protected with `@PreAuthorize` using roles `SUPER_ADMIN`, `TENANT_ADMIN`, `AGENT`.
- [ ] Request records validated (`@Valid`, `@NotBlank`, `@Size`, …). Phone numbers normalized to E.164 in the service.
- [ ] Errors: throw domain exceptions mapped to `ProblemDetail` by the shared `@RestControllerAdvice`
      (404 for "not found or not in your tenant" — never reveal that a row exists in another tenant).
- [ ] Lists are paginated (`Pageable`) and filterable; no unbounded `findAll()`.
- [ ] Long-running work (STT, imports) is enqueued as a JobRunr job; the endpoint returns `202 Accepted` with a status
      the UI can poll.
- [ ] Times: accept/return ISO-8601 with offset; interpret "tomorrow"/"today" in `Europe/Istanbul`.
- [ ] Text written by the user is never overwritten by the system — append with timestamp + source.
- [ ] No LLM/AI client unless the issue is in Phase 6.
- [ ] Tests: happy path, validation failure, and a **cross-tenant** test (tenant B gets 404 for tenant A's id).
- [ ] `make backend-test` passes, then commit + push (`refs #N`).
