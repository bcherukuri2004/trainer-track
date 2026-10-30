# TrainerTrack

Trainer clock-in/out and branch tracking for Airexon Global. Trainers sign in on their phone and clock
in and out; GPS coordinates and server timestamps are recorded automatically. The system tags each
event to the nearest active admin-configured location, while administrators review location and hours,
manage trainers and locations, monitor live clock records and export reports.

| Part | Stack |
|---|---|
| Frontend | React 19, Vite 8, TypeScript, TanStack Query |
| Backend | Java 21, Spring Boot 4.0, Spring Security + JWT, Spring Data JPA / Hibernate 7, Flyway |
| Database | MySQL 8.4+ (H2 in automated tests) |
| Exports | CSV (UTF-8 with BOM) and Excel `.xlsx` (Apache POI) |
| Deployment | Docker Compose: MySQL, backend, nginx (frontend), Caddy (automatic HTTPS) |

---

## Features (mapped to the project brief)

**Authentication and access control.** One sign-in for both roles, BCrypt password hashing, JWT
(12 h) checked against the database on every request so **logout, deactivation and password changes
take effect immediately on every device**. Login throttling (5 tries per account per 15 min, plus a
per-IP cap), and a full sign-in/sign-out audit trail.

**Trainer management.** Add, edit, deactivate/reactivate, reset password, per-trainer stats.
Deactivating a trainer signs them out; any active clock record remains unchanged and is handled by
the automatic session-duration limit.

**Branch management.** Code, name, address, coordinates, allowed radius (10–5000 m), open/closed.
Admins define each work location, its coordinates, and its radius. Trainers never select a location.

**Clock event location.** At clock-in and clock-out, the browser captures a high-accuracy GPS fix and
the server records it with the event timestamp. The nearest active configured location is assigned
automatically. Out-of-radius or imprecise fixes do not prevent clocking; they are flagged for admin
review with their accuracy and distance retained.

**Clock records.** Each clock-in creates a record; clock-out completes it. A trainer may create
multiple sequential records at different locations in one day, with only one active record at a time.
Clock-out always completes even if GPS is unavailable, and the record is flagged for review. Records
forgotten past the configured maximum duration are automatically closed and flagged.

**Dashboards.** Trainer: clock-in/out control with a running clock, plus today/week/month figures and
recent clock records. Admin: who is clocked in right now (auto-refreshes), today's figures and recent
clock records.

**History and monitoring.** Clock records are filterable by trainer, location, status, review status
and date range. Admins can mark completed records reviewed or flag them for follow-up with a reason;
original clock times and GPS readings are read-only. Sign-in activity and GPS event logs are retained.
Filters live in the URL, so a filtered view can be bookmarked.

**Administrators.** Several admins can manage the system. You can't deactivate yourself, and the
last active admin can't be deactivated, even if two admins try at the same instant.

**Change history.** An append-only record of every administrator (and system) change, with field-level
before/after values, written in the same transaction as the change.

**CSV import.** Bulk-add trainers or branches with a full preview. All-or-nothing; blank trainer
passwords get a generated temporary password shown once.

**Housekeeping.** Sessions left running past `SESSION_MAX_HOURS` (default 12) are closed automatically
and flagged. Optional `LOCATION_RETENTION_DAYS` erases raw GPS coordinates after N days while keeping
distances and results (off by default: a decision for the client's privacy policy).

**Phone-friendly.** Installable to the home screen, offline banner, automatic retry of start/end on
dropped connections, and a clear message (returning to the same page) when a sign-in expires.

**Face clock-in (optional, per trainer).** A trainer who consents saves a face fingerprint on their phone
(Account page); after that, one button clocks them in when out and out when in, after matching their face.
The photo never leaves the phone: the browser turns it into 128 numbers, and the server compares those with
the stored set (match when the distance is under 0.5). A wrong face is refused and logged; repeats within 2
minutes are ignored; an enrolled trainer using the plain button is flagged. Admins can reset a trainer's face,
and trainers can delete theirs. Limits: a printed photo can fool basic matching (a blink check is phase 2).

**Schedule.** Admins plan where each trainer should be: trainer + branch + date, with an optional time,
topic and note. Trainers see today's plan (with a Directions link) and the next two weeks on their phone.
Clocking in at the scheduled branch marks the assignment *Done*; clocking in somewhere else is allowed but
flagged ("not the scheduled branch"). Trainers with nothing scheduled are never flagged. When two branches are
both in range, the scheduled one wins.

**Reports and export.** Daily summary, sessions, trainer activity, branch activity, verifications,
for any range up to 366 days. Preview on screen, download as Excel or CSV. Exports are protected
against spreadsheet formula injection.

All times are shown in India time (`Asia/Kolkata`, configurable) and stored in UTC.

---

## Decisions the brief left open

| Question | Decision |
|---|---|
| How is a location chosen? | The nearest active admin-configured location is assigned from GPS; the trainer does not choose. |
| What if a GPS fix is outside the radius or imprecise? | Clocking still succeeds. The record is flagged with the GPS result for administrator review. |
| Can a trainer clock in at multiple locations in one day? | Yes, sequential clock records are allowed; only one may be active at a time. |
| Can admins edit recorded clock times or GPS? | No. Admins can mark completed records reviewed or flag them for follow-up; source event data remains unchanged. |
| Branch or trainer deleted? | Never hard-deleted (history must stay intact); they are deactivated/closed instead. |
| Imprecise location? | Recorded but flagged for review above ±200 m (`app.gps.max-accuracy-meters`). |

---

## Running locally

Prerequisites: Java 21, Node 20+, a MySQL 8+ server. (On the original dev machine everything lives in
`.tools/` and is loaded with `source activate.sh`, which also provides `tt_db_start`/`tt_db_stop` for a
private MySQL on port 3307.)

```bash
# 1. Database (any MySQL 8+). Example for a fresh server:
mysql -uroot -e "CREATE DATABASE trainertrack; CREATE USER 'tt'@'localhost' IDENTIFIED BY 'tt_dev_pw'; GRANT ALL ON trainertrack.* TO 'tt'@'localhost';"

# 2. Backend on :8080 (dev profile: local DB, demo data, dev admin)
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# 3. Frontend on :5173 (proxies /api to :8080)
cd frontend && npm ci && npm run dev
```

The dev profile (`backend/src/main/resources/application-dev.yml`) expects MySQL at `127.0.0.1:3307`;
change the URL there if yours is on 3306. It creates:

| Account | Email | Password |
|---|---|---|
| Admin | `admin@trainertrack.local` | `Admin@12345` |
| Trainer | `trainer@trainertrack.local` | `Trainer@123` |

plus two demo branches in Hyderabad. **Dev only**: these never exist in production.

> Location needs a **secure context**. `localhost` counts, but to test on a real phone you
> must serve over HTTPS (deploy, or use a tunnel such as `cloudflared tunnel --url http://localhost:5173`).

---

## Tests

```bash
cd backend && ./mvnw test           # unit + API tests (H2, no MySQL needed); JaCoCo report in target/site/jacoco
cd frontend && npm test             # unit/component tests (Vitest + Testing Library)
cd frontend && npm run coverage     # same, with a coverage report
cd frontend && npm run e2e          # Playwright browser tests incl. axe accessibility scans (needs backend + frontend running)
```

Postman: `docs/postman/TrainerTrack.postman_collection.json` (set `baseUrl`, run *Log in as admin* first).
Branch QR tools remain available to administrators for legacy use; trainers clock in/out using GPS and do not scan QR codes.
CI: `.gitlab-ci.yml` runs all of the above and builds images on `main`.

The tests deliberately try to break things: forged/`alg:none`/revoked tokens, role escalation, other
trainers' records, out-of-range and imprecise GPS, concurrent clock-in attempts,
parallel password guessing, duplicate-create races, multibyte
passwords, oversized input, bad dates, formula injection in exports, and 5,000-row Excel files.
E2E tests fake the phone's location and drive the real UI on a Pixel-sized viewport.

---

## Deploying (HTTPS)

```bash
cd deploy
cp .env.example .env      # fill in DOMAIN, DB passwords, JWT_SECRET (openssl rand -base64 48), first admin
docker compose up -d --build
```

- Point the domain's DNS A record at the server and open ports 80/443. Caddy fetches and renews the
  TLS certificate automatically.
- The first admin is created from `ADMIN_EMAIL` / `ADMIN_PASSWORD` on first start only. Sign in and
  change that password.
- The backend **refuses to start** without a `JWT_SECRET` of at least 32 bytes.
- MySQL data lives in the `db-data` volume. Back it up (`docker compose exec db mysqldump ...`).
- Database changes are applied automatically by Flyway on startup (`backend/src/main/resources/db/`).
- **Backups:** `deploy/backup.sh` (cron it nightly; keeps 14 days, refuses incomplete dumps, exits
  non-zero on failure) and `deploy/restore.sh <file>` (asks you to type RESTORE). The round trip was
  verified: every table identical after restore.

### Configuration (backend environment variables)

| Variable | Required | Meaning |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | yes | JDBC connection |
| `JWT_SECRET` | yes | ≥ 32 bytes, random |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NAME` | first run | Bootstrap administrator |
| `APP_TIMEZONE` | no | Business timezone for "today" and reports (default `Asia/Kolkata`) |
| `SESSION_MAX_HOURS` | no | Auto-close sessions running longer than this (default 12) |
| `LOCATION_RETENTION_DAYS` | no | Erase raw GPS coordinates after N days; 0 = keep (default) |
| `CORS_ALLOWED_ORIGINS` | no | Only if the frontend is served from a different origin (not needed with the bundled nginx) |

---

## API overview

All endpoints are under `/api`, JSON in/out, `Authorization: Bearer <token>`. Errors look like
`{ "status": 422, "code": "OUT_OF_RANGE", "message": "...", "fieldErrors": {} }`.

| Area | Endpoints |
|---|---|
| Auth | `POST /auth/login`, `POST /auth/logout`, `GET /auth/me`, `POST /auth/change-password` |
| Trainer | `GET /trainer/dashboard`, `POST /trainer/sessions/start` (GPS clock-in), `POST /trainer/sessions/{id}/end` (GPS clock-out), `GET /trainer/sessions/active`, `GET /trainer/sessions` |
| Admin: people & places | `GET/POST /admin/trainers`, `GET/PUT /admin/trainers/{id}`, `PATCH /admin/trainers/{id}/status`, `POST /admin/trainers/{id}/reset-password`, `GET/POST /admin/branches`, `GET/PUT /admin/branches/{id}`, `PATCH /admin/branches/{id}/status`; branch QR regeneration is retained for legacy admin use |
| Admin: monitoring | `GET /admin/dashboard`, `GET /admin/sessions`, `GET /admin/sessions/active`, `GET /admin/sessions/{id}`, `POST /admin/sessions/{id}/review`, `GET /admin/verifications`, `GET /admin/auth-events` |
| Admin: accounts, history, import | `GET/POST /admin/admins`, `PUT /admin/admins/{id}`, `PATCH /admin/admins/{id}/status`, `POST /admin/admins/{id}/reset-password`, `GET /admin/audit`, `POST /admin/import/{trainers\|branches}` (`{csv, dryRun}`) |
| Admin: schedule | `GET/POST /admin/assignments`, `PUT/DELETE /admin/assignments/{id}`; trainer: `GET /trainer/assignments` (today + 14 days) |
| Admin: reports | `GET /admin/reports/{daily-summary\|sessions\|trainer-activity\|branch-activity\|verifications}?from=YYYY-MM-DD&to=YYYY-MM-DD&format=json\|csv\|xlsx` |

List endpoints take `page` (0-based) and `size` (max 100) plus the filters shown in the UI.

---

## Security notes and known limits

- **Location can be faked.** A browser cannot prove a GPS reading is genuine (developer tools and
  mock-location apps can override it). TrainerTrack records coordinates, accuracy and the server
  timestamp at each clock event; administrators must review suspicious or out-of-radius records.
- **Security testing done:** four independent agents attacked a live instance (auth/JWT/IDOR/business
  logic, injection/malformed input/DoS, frontend/deployment/dependencies, races/data integrity). Findings
  were fixed and regression-tested: spoofable client IP via `Forwarded`, a lockout counting race,
  deadlocks surfacing as 500s, stale reads on admin close, dev secrets inside the jar. `npm audit`: 0.
- **Performance (laptop, 512 MB heap, 50k sessions + 120k checks):** lists and dashboard 10–120 ms; one-year
  reports 1–2 s (Excel included); 20 concurrent users ≈170 req/s, p95 0.3 s, no errors.
- **Throttling is in-memory**, which is correct for the single backend instance this deployment
  runs. If you ever run several backend instances, move it to a shared store (e.g. Redis).
- **Lockout can be triggered by others.** Five wrong passwords lock that account for 15 minutes,
  so someone who knows a trainer's email can briefly lock them out. This is the usual trade-off
  against password guessing; admins can see it in Sign-in activity.
- The JWT is stored in the browser's local storage. The strict Content-Security-Policy served by
  nginx (no inline or third-party scripts) is what protects it.

---

## Project layout

```
backend/   Spring Boot app: auth, user, branch, verification, session, dashboard, report, audit, importer
frontend/  React app: src/pages/trainer (mobile), src/pages/admin (desktop), e2e/ Playwright tests
deploy/    docker-compose.yml, Caddyfile, .env.example, backup.sh, restore.sh
docs/      USER_GUIDE.md (plain-English guide for trainers and admins), postman/ collection
```
