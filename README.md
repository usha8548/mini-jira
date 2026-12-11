# Mini Jira — Multi-Tenant Issue Tracker

A multi-tenant issue tracker built with **Java 21**, **Spring Boot 3.5**, **PostgreSQL**, **Flyway**, **Spring Security (stateless JWT)**, and a lightweight **Vanilla JS** Kanban UI.

---

## System Architecture & Stack

```text
Browser (Static Kanban UI: index.html / styles.css / app.js)
   │  HTTPS / REST + Bearer JWT
   ▼
Spring Boot 3.5 (Java 21)
   ├── SecurityConfig + JwtAuthenticationFilter (Stateless HS256 JWT)
   ├── Controllers (/api/health, /api/auth/**, /api/orgs/**)
   ├── GlobalExceptionHandler (@RestControllerAdvice -> uniform JSON errors)
   ├── Services
   │     ├── TenantAccessService (org membership + role hierarchy)
   │     ├── IssueService (@Transactional state machine + audit logging + keyset paging)
   │     └── AuthService / ProjectService / OrganizationService
   └── Spring Data JPA + Hibernate (ddl-auto: validate)
         │
         ▼
PostgreSQL 16 (schema & seed managed by Flyway V1__init.sql / V2__seed.sql)
```

| Layer | Technology |
| --- | --- |
| Language & Runtime | Java 21 (Temurin JRE 21 runtime container) |
| Web & Validation | Spring Web (`spring-boot-starter-web`), Jakarta Bean Validation |
| Security & Auth | Spring Security, BCrypt, JJWT `0.12.6` (stateless Bearer tokens) |
| Persistence & Migrations | Spring Data JPA / Hibernate, PostgreSQL, Flyway (`flyway-database-postgresql`) |
| Frontend | Vanilla HTML, CSS, and JavaScript served from `src/main/resources/static/` |
| Packaging & CI | Multi-stage Docker, Docker Compose, GitHub Actions (`.github/workflows/ci.yml`) |

---

## Database Schema & Multi-Tenant ER Summary

Migrations live in `src/main/resources/db/migration/`: `V1__init.sql` (core schema), `V2__seed.sql` (idempotent demo seed), and `V3__organization_invitations.sql` (single-use, expiring invitation tokens).

```text
organizations (id, name, slug, created_at)
  ├──< organization_invitations (id, email, role, token_hash, expires_at, accepted_at)
  ├──< organization_members (id, organization_id, user_id, role, joined_at) >── users (id, email, full_name, password_hash)
  └──< projects (id, organization_id, key_code, name, description)
         └──< issues (id, organization_id, project_id, issue_number, title, description,
                      status, priority, reporter_id, assignee_id, version, created_at, updated_at)
                └──< issue_activity_logs (id, issue_id, actor_id, action_type, old_value, new_value, created_at)
```

Key relational & tenant-isolation invariants:
- **Membership uniqueness**: `UNIQUE (organization_id, user_id)` with `CHECK (role IN ('OWNER','ADMIN','MEMBER','VIEWER'))`.
- **Composite tenant-safe FK**: `projects` defines `UNIQUE (organization_id, id)` so `issues` enforces `FOREIGN KEY (organization_id, project_id) REFERENCES projects(organization_id, id) ON DELETE CASCADE`, making it impossible at the database level to link an issue to a project from another organization.
- **Per-project issue numbering**: `UNIQUE (project_id, issue_number)` with optimistic locking via `version BIGINT`.
- **Query indexes**: `idx_issues_org_proj_status(organization_id, project_id, status)`, `idx_issues_assignee(assignee_id)`, and `idx_activity_issue_created(issue_id, created_at DESC)`.

---

## Key API Examples

### Authentication
```bash
# Register
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"dev@acme.dev","fullName":"Dev User","password":"Password123!"}'

# Login (returns accessToken)
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@acme.dev","password":"Password123!"}'
```

### Organizations, Projects & Issues
```bash
# Create an organization (creator becomes OWNER)
curl -X POST http://localhost:8080/api/orgs \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"Product Engineering"}'

# Create a project (ADMIN or OWNER)
curl -X POST http://localhost:8080/api/orgs/1/projects \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"keyCode":"OPS","name":"Operations","description":"Operations work"}'

# Create a seven-day invitation (OWNER only); share the returned token as a link
curl -X POST http://localhost:8080/api/orgs/1/invitations \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"email":"teammate@example.com","role":"MEMBER"}'

# The invited user signs in with that email and accepts the invitation
curl -X POST http://localhost:8080/api/org-invitations/accept \
  -H "Authorization: Bearer $INVITEE_TOKEN" -H "Content-Type: application/json" \
  -d '{"token":"TOKEN_FROM_INVITATION_RESPONSE"}'

# Change a member role (OWNER only)
curl -X PATCH http://localhost:8080/api/orgs/1/members/3 \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"role":"ADMIN"}'

# Remove a non-owner member (OWNER only)
curl -X DELETE http://localhost:8080/api/orgs/1/members/3 \
  -H "Authorization: Bearer $TOKEN"

# List caller's organizations and roles
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/orgs

# List projects in an organization (VIEWER+)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/orgs/1/projects

# Create an issue (MEMBER+)
curl -X POST http://localhost:8080/api/orgs/1/projects/1/issues \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"title":"Add rate limiting","priority":"HIGH","assigneeId":2}'

# Filter, case-insensitive search (q), and keyset cursor pagination (limit capped at 50)
curl -H "Authorization: Bearer $TOKEN" \
  "http://localhost:8080/api/orgs/1/projects/1/issues?status=TODO&priority=HIGH&q=rate&limit=20"
```

Response payload:
```json
{
  "items": [ ... ],
  "nextCursor": "aWQ6MTI",
  "hasMore": true
}
```

```bash
# Transition issue status (writes immutable row to issue_activity_logs atomically)
curl -X PATCH http://localhost:8080/api/orgs/1/projects/1/issues/1/status \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"IN_PROGRESS","version":0}'

# Fetch audit history for an issue
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/orgs/1/projects/1/issues/1/activity
```

### Standard Error Responses (`401` / `403` / `409`)
All errors return a uniform JSON envelope without stack traces:
```json
{
  "timestamp": "2026-12-11T12:00:00Z",
  "status": 409,
  "error": "Conflict",
  "message": "Invalid status transition from BACKLOG to DONE",
  "path": "/api/orgs/1/projects/1/issues/1/status"
}
```
- `401 Unauthorized`: Missing, malformed, or expired Bearer JWT token, or invalid login credentials.
- `403 Forbidden`: Caller is not a member of `orgId` (cross-tenant access) or lacks the required role (e.g. `VIEWER` attempting `POST`/`PATCH`/`DELETE`).
- `409 Conflict`: Disallowed workflow status transition, duplicate email/project key, or optimistic locking `version` mismatch.

---

## Engineering Trade-offs

1. **Keyset (Cursor) Pagination vs. Offset Pagination**
   - *Choice*: `GET .../issues` orders deterministically by `id DESC`, applies `id < cursorId` decoded from an opaque Base64 cursor, and fetches `limit + 1` rows (capped at `50`) to compute `hasMore` without executing a `COUNT(*)` query.
   - *Trade-off*: Eliminates offset scan degradation and duplicate/skipped cards when issues are created while paginating, at the cost of not supporting arbitrary page-number jumps ("Page 7").
2. **Transactional Audit Logging + Explicit Workflow State Machine vs. DB Triggers / Eventual Consistency**
   - *Choice*: `IssueStatus.canTransitionTo(...)` enforces workflow rules in `IssueService` (`BACKLOG -> TODO -> IN_PROGRESS -> IN_REVIEW -> DONE` plus controlled rework moves), and status/assignee updates write `issue_activity_logs` inside the same `@Transactional` boundary alongside `@Version` optimistic locking.
   - *Trade-off*: Guarantees strong consistency between issue state and audit history without cross-service sagas or hidden trigger logic, while keeping transition rules testable in plain Java unit/integration tests.
3. **Shared-Schema Tenant-Scoped RBAC + Composite Foreign Keys vs. Schema-per-Tenant Isolation**
   - *Choice*: All tenants share one PostgreSQL schema with `organization_id` scoping enforced in `TenantAccessService` (`OWNER > ADMIN > MEMBER > VIEWER`, returning `403` for non-members so org IDs are not enumerable) and reinforced at the DB layer via `FOREIGN KEY (organization_id, project_id) REFERENCES projects(organization_id, id)`.
   - *Trade-off*: Keeps Flyway migrations, connection pooling, and cross-org user memberships (`organization_members`) simple and scalable, while requiring every repository query under `/api/orgs/{orgId}/**` to explicitly pass `orgId`.

---

## Running Locally

### Option 1: Docker Compose (PostgreSQL + App)
```bash
cp .env.example .env
# Edit .env if you want custom credentials or JWT_SECRET
docker compose up --build
```
Open `http://localhost:8080` in your browser. Compose manages container names automatically (no fixed `container_name`), preventing collisions between separate checkouts. The default named database volume preserves the volume created by the previous Mini Jira ZIP. If you are upgrading from an earlier version that used fixed names, stop the old containers first with `docker stop mini-jira-app mini-jira-postgres` (this does not delete volumes), then run Compose again. You can override `POSTGRES_VOLUME_NAME` in `.env` when intentionally using a different database volume.

### Option 2: Run with Maven Wrapper (external PostgreSQL)
```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/mini_jira"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "your_password"
$env:JWT_SECRET = "replace-with-a-random-secret-key-at-least-32-chars"
.\mvnw.cmd spring-boot:run
```

### Seeded Demo Accounts (via `V2__seed.sql`, password: `Password123!`)
- `alice@acme.dev` — `OWNER` of `Acme Engineering` (`CORE`), `ADMIN` of `Nova Labs` (`WEB`)
- `bob@acme.dev` — `MEMBER` of `Acme Engineering`, `VIEWER` of `Nova Labs`
- `carol@novalabs.dev` — `OWNER` of `Nova Labs`, `VIEWER` of `Acme Engineering`

### Running Tests
```powershell
.\mvnw.cmd test
```
The main integration suite runs against an in-memory H2 database configured in PostgreSQL compatibility mode (`src/test/resources/application-test.yml`). A separate Testcontainers test starts PostgreSQL 16, applies the real Flyway migrations, and verifies the seeded schema; it is automatically skipped when Docker is unavailable. GitHub Actions runs the full test suite and builds the Docker image.
