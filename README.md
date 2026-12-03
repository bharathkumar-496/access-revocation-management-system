# Access Revocation Management System

A full-stack app where an **admin grants and revokes user access**, and a **revoked user can never restore their own access**. Built as the Java FSD individual project (FSD-34).

## Live links

| Part | URL |
|------|-----|
| Frontend | _to be added after deployment_ |
| Backend API | _to be added after deployment_ |
| Backend health check (shows the DB is connected) | _backend URL_ + `/api/health` |

> The backend runs on a free plan that sleeps when idle. Open the health-check link a minute before a demo so it has time to wake up.

## Tech stack

| Layer | Technology |
|-------|------------|
| Backend | Java 17, Spring Boot 3.5 (Web, Security, Data JPA, Validation), jjwt 0.13, BCrypt |
| Database | PostgreSQL (Neon in production, local Postgres for development) |
| Frontend | React 19, Vite, React Router, Axios |
| Hosting | Frontend on Vercel, backend as a Docker web service on Render, database on Neon |
| Tests | JUnit 5 + MockMvc integration tests (H2 in PostgreSQL mode), including attack tests |

## Roles and permissions

| Action | USER | ADMIN |
|--------|:----:|:-----:|
| Register and log in | ✅ | ✅ (needs the admin signup code) |
| See own profile and access status (`GET /api/me`) | ✅ | ✅ |
| Open the protected resource | ✅ only while status is `ACTIVE` | ❌ |
| List all users with their status | ❌ | ✅ |
| Grant access to a user | ❌ | ✅ |
| Revoke access from a user | ❌ | ✅ |
| See the access history | ❌ | ✅ |

Access statuses: `NOT_GRANTED` (every new user starts here), `ACTIVE`, `REVOKED`. Grant and revoke apply to USER accounts; admin accounts are always `ACTIVE`.

## How the critical rule is enforced

"Revoked access can't be restored by the user; only an ADMIN can restore it" is enforced in layers:

1. **No user-facing write path.** No endpoint a USER can call changes `access_status`. Status changes only in `AccessService`, reached only through `/api/admin/**`.
2. **Role check at the route and the method.** `SecurityConfig` restricts `/api/admin/**` to `ROLE_ADMIN`, and `AdminController` and `AccessService` also carry `@PreAuthorize("hasRole('ADMIN')")`.
3. **Status and role are read from the database on every request, not from the token.** The JWT holds only the user id and role. `JwtAuthenticationFilter` loads the user row on each request, so a revoke takes effect on the very next request even if the user still holds a valid token.
4. **No restore by re-registering.** Email is unique (case-insensitive), so a revoked user can't sign up again with the same email. Registration has no role or status field; anything like that sent in the body is ignored.
5. **No admin self-signup.** Registering as ADMIN requires the **admin signup code** (see below). Without it, any user could make themselves admin and restore their own access.
6. **A protected resource to prove it.** `GET /api/user/resource` works only when the caller's status is `ACTIVE`; otherwise it returns `403` with `ACCESS_REVOKED` or `ACCESS_NOT_GRANTED`.

Every grant or revoke writes an `access_history` row **in the same transaction** as the status change, so the history can never drift from the real status.

### Other protections

- **Brute-force limit:** after 10 failed logins or 10 wrong admin codes from one IP within 15 minutes, further attempts get `429 TOO_MANY_ATTEMPTS` until the window passes.
- **Forged tokens are refused:** unsigned (`alg: none`), tampered, expired, or signed-with-another-key tokens all get `401`. Even a validly signed token that claims `ADMIN` doesn't help, because the role is read from the database.
- **Path tricks are blocked:** `/api//admin`, `/api/user/../admin`, encoded dots and slashes, and `;` parameters are rejected by Spring Security's firewall (`400`).
- **CORS:** only the configured frontend origin may call the API from a browser.
- **Passwords:** BCrypt-hashed; passwords over 72 bytes are refused (`400`) because BCrypt ignores anything past that.

These are covered by `SecurityAttackTest` and `AccessRevocationFlowTest` (13 tests).

## Admin signup code

- ADMIN can only be chosen at registration, by sending a valid `adminCode`. The Register page has a "Register as admin" checkbox that shows the code field.
- The code lives **only on the server**, in the `ADMIN_SIGNUP_CODE` environment variable. It is never in the frontend or the repository.
- A wrong code returns `403 INVALID_ADMIN_CODE`. If `ADMIN_SIGNUP_CODE` is empty, admin signup is disabled (`403 ADMIN_SIGNUP_DISABLED`).
- There is no endpoint to change a role after registration, so a user can never edit their own role.
- The code is compared in constant time. Share it only with people who should be admins, and change it on the host if it leaks.

## API endpoints

All endpoints are under `/api`. Send the token as `Authorization: Bearer <token>`.

| Method and path | Who | What it does |
|-----------------|-----|--------------|
| `POST /api/auth/register` | Public | Creates a USER (or an ADMIN with a valid `adminCode`). Body: `{ name, email, password, adminCode? }` |
| `POST /api/auth/login` | Public | Returns `{ token, tokenType, expiresInSeconds, user }` |
| `GET /api/health` | Public | `{ status, database }`; also touches the DB |
| `GET /api/me` | USER, ADMIN | Current profile, role and access status from the DB |
| `GET /api/user/resource` | USER | Protected content; `403` unless status is `ACTIVE` |
| `GET /api/admin/users` | ADMIN | All users with their current status |
| `PUT /api/admin/users/{id}/grant` | ADMIN | Sets `ACTIVE` and logs `GRANTED`. Optional body `{ reason }` |
| `PUT /api/admin/users/{id}/revoke` | ADMIN | Sets `REVOKED` and logs `REVOKED`. Optional body `{ reason }` |
| `GET /api/admin/history?userId=` | ADMIN | Full history, newest first, optionally for one user |

Errors are JSON: `{ timestamp, status, error, message, path }`.

| Status | Meaning |
|--------|---------|
| `400` | Validation failed, or the target is not a USER account |
| `401` | Missing, invalid or expired token, or wrong email/password |
| `403` | Wrong role, wrong admin code, or access revoked / not granted |
| `404` | User not found |
| `409` | Email already registered, or access is already in that state |
| `429` | Too many failed logins or admin-code attempts; wait 15 minutes |

## Database schema

Tables are created by JPA (`spring.jpa.hibernate.ddl-auto=update`).

**users**

| Column | Type | Notes |
|--------|------|-------|
| `id` | bigint, PK | identity |
| `name` | varchar(100) | |
| `email` | varchar(255) | unique, stored lower-case |
| `password_hash` | varchar(255) | BCrypt |
| `role` | varchar(20) | `USER` or `ADMIN` |
| `access_status` | varchar(20) | `NOT_GRANTED`, `ACTIVE` or `REVOKED` |
| `created_at`, `updated_at` | timestamp | |

**access_history**

| Column | Type | Notes |
|--------|------|-------|
| `id` | bigint, PK | identity |
| `user_id` | bigint, FK → users.id | the user whose access changed (indexed) |
| `action` | varchar(20) | `GRANTED` or `REVOKED` |
| `performed_by` | bigint, FK → users.id | the admin who made the change |
| `reason` | varchar(500) | optional |
| `created_at` | timestamp | |

## Project structure

```
backend/                     Spring Boot REST API
  src/main/java/com/arms/
    controller/              Auth, Me, Admin, UserResource, Health
    service/                 AuthService, AccessService (only place status changes)
    repository/              Spring Data JPA repositories
    entity/                  User, AccessHistory, enums
    dto/                     Request and response records
    security/                JWT service and filter, SecurityConfig
    exception/               ApiException and global JSON error handler
  src/test/                  Integration tests for the checklist
  Dockerfile                 Image used by Render
frontend/                    React app (Vite)
  src/pages/                 Login, Register, UserDashboard, AdminDashboard
  src/components/            Navbar, ProtectedRoute, StatusBadge
  src/api/                   Axios client and endpoint functions
  src/context/               Auth state
render.yaml                  Render blueprint for the backend
```

## Environment variables

Secrets are never committed. Locally they go in `backend/.env` and `frontend/.env` (both git-ignored); copy the `.env.example` files.

**Backend**

| Name | Example | Purpose |
|------|---------|---------|
| `DB_URL` | `jdbc:postgresql://localhost:5432/arms` | JDBC URL. For Neon add `?sslmode=require` |
| `DB_USERNAME` | `arms` | DB user |
| `DB_PASSWORD` | | DB password |
| `JWT_SECRET` | `openssl rand -base64 48` | HMAC key, at least 32 characters |
| `JWT_EXPIRY` | `60` | Token lifetime in minutes |
| `FRONTEND_ORIGIN` | `http://localhost:5173` | Allowed CORS origin(s), comma-separated |
| `ADMIN_SIGNUP_CODE` | | Code required to register as ADMIN; empty disables admin signup |
| `PORT` | `8080` | Set automatically by Render |

**Frontend**

| Name | Example | Purpose |
|------|---------|---------|
| `VITE_API_URL` | `http://localhost:8080` | Backend base URL, no trailing slash |

## Run locally

Prerequisites: Java 17, Node 20+, PostgreSQL 14+.

1. **Create the database**

   ```bash
   psql -d postgres -c "CREATE ROLE arms LOGIN PASSWORD 'change-me';" -c "CREATE DATABASE arms OWNER arms;"
   ```

2. **Start the backend** (http://localhost:8080)

   ```bash
   cd backend
   cp .env.example .env    # then edit the values
   ./mvnw spring-boot:run
   ```

3. **Start the frontend** (http://localhost:5173)

   ```bash
   cd frontend
   cp .env.example .env
   npm install
   npm run dev
   ```

4. **Run the tests** (in-memory H2, no Postgres needed)

   ```bash
   cd backend
   ./mvnw test
   ```

## Deployment

1. **Database (Neon):** create a project and copy the connection details. Neon gives `postgresql://USER:PASSWORD@HOST/DB?sslmode=require`; for Spring set `DB_URL=jdbc:postgresql://HOST/DB?sslmode=require` and put the user and password in `DB_USERNAME` and `DB_PASSWORD`.
2. **Backend (Render):** create a Web Service from this repo with root directory `backend` and runtime Docker (or use `render.yaml` as a Blueprint). Set the backend environment variables. Health check path: `/api/health`.
3. **Frontend (Vercel):** import the repo with root directory `frontend` (framework Vite). Set `VITE_API_URL` to the Render URL. `vercel.json` rewrites all paths to `index.html` so page refreshes work.
4. Set `FRONTEND_ORIGIN` on Render to the Vercel URL and redeploy the backend.

## Demo checklist

- [ ] A new user registers and sees **Not granted**.
- [ ] An admin grants access; the user sees **Active** and can open the protected resource.
- [ ] The admin revokes access; the user's next request with the same token gets `403`.
- [ ] The user calls a grant or revoke endpoint directly; it returns `403`.
- [ ] The user tries to register again with the same email; it is rejected (`409`).
- [ ] Registering as admin without the right signup code fails (`403`).
- [ ] A request with no token or a bad token returns `401`.
- [ ] History shows each grant and revoke with which admin did it and when.
- [ ] Restart the backend; all statuses and history are still there.
