# Banking — double-entry ledger + console

A small core-banking backend built with **Java 21 + Spring Boot 4.2 + PostgreSQL + Flyway**,
plus a zero-build operator console served from the same origin.
The ledger is the source of truth: no balance is ever stored as a mutable column, every
money movement is a balanced journal entry, and the trial balance must always net to zero.

## Why this shape

| Decision | Reason |
| --- | --- |
| Every movement is a `journal_entries` row with two or more `journal_lines` | Debits and credits are written together, so money can never appear or vanish. |
| Customer balances are derived (`sum(credits) - sum(debits)`) | No cached balance to drift; the statement and the balance read the same data. |
| Each customer account gets a GL liability sub-account under `2000` | Trial balance covers customer deposits without special-case reporting. |
| `numeric(19,2)` for money | No floating point errors, exactly two decimal places. |
| Row locks (`select ... for update`) in deterministic order | Concurrent withdrawals can't overdraw; opposite transfers can't deadlock. |
| `Idempotency-Key` + request fingerprint | Retried transfers return the original entry instead of moving money twice. |
| Flyway migrations | Schema changes are versioned and reviewable. |

## Run it (only JDK 21 required)

```powershell
cd "C:\DRIVE D\banking"
.\mvnw.cmd spring-boot:run
```

The default profile starts a **real PostgreSQL server inside the JVM** (embedded, random
port) so there is nothing to install. Flyway applies `V1__init.sql`, `V2__chart_of_accounts.sql`,
`V3__auth_and_audit.sql`, `V4__reversals_and_adjustments.sql`,
`V5__account_lifecycle_and_holds.sql` and `V6__fees_and_interest_accruals.sql` on startup.
Data is temporary and resets when the process ends.

```powershell
curl.exe http://localhost:8080/api/v1/health
# {"status":"ok"}
```

Then open **http://localhost:8080/** for the console. It is served by Spring Boot itself, so
there is no Node build, no second server, and no CORS: the UI and `/api/v1` share an origin.

### Run against a normal PostgreSQL server

```powershell
docker compose up -d db
$env:SPRING_PROFILES_ACTIVE = "postgres"
.\mvnw.cmd spring-boot:run
```

Or point at any server:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/banking"
$env:DB_USER = "banking"
$env:DB_PASSWORD = "banking"
$env:SPRING_PROFILES_ACTIVE = "postgres"
.\mvnw.cmd spring-boot:run
```

### Operator sign-in and roles

`/api/v1/**` is protected by server-side cookie sessions (`AASHA_SESSION`, HttpOnly, SameSite=Lax).
The first ADMIN user is seeded when the `users` table is empty from **`APP_USER` / `APP_PASSWORD`**
(defaults **`admin` / `admin`**); override them before first start. After that, passwords are stored
only as BCrypt hashes and operators are managed through `/api/v1/users` (ADMIN only).

| Role | Read ledger | Post deposits / withdrawals / transfers / reversals / adjustments | Users | Audit log |
| --- | --- | --- | --- | --- |
| `ADMIN` | yes | yes | yes | yes |
| `TELLER` | yes | yes | no | no |
| `AUDITOR` | yes | no (403) | no | yes |

`/api/v1/health`, `/api/v1/auth/status`, `/api/v1/auth/login` and `/api/v1/auth/logout` are public;
the console HTML/assets stay public and show the sign-in screen. Signed-in operators can change
their own password (`POST /api/v1/auth/change-password`), which revokes all of their sessions.
Money-moving actions, customer/account creation, login success/failure and user changes are written
to the append-only `audit_log` table with actor, action, entity, amount and currency.

```powershell
$env:APP_USER = "admin"
$env:APP_PASSWORD = "choose-a-password"   # only used to seed the first ADMIN
.\mvnw.cmd spring-boot:run
```

### Tests

```powershell
.\mvnw.cmd test
```

Tests start their own embedded PostgreSQL, boot the full app on a random port and drive it
over HTTP: deposits/withdrawals, insufficient funds, statement, transfer replay,
concurrent withdrawals, balanced trial balance, cookie login/logout, role enforcement,
user management, reversal/void entries, manual adjustments with reason codes, overdraft
behaviour, reversal links, account freeze/unfreeze/dormant/reactivate/close transitions,
available-balance holds and concurrent hold-vs-withdrawal races, fee postings to `4000`,
savings interest-rate validation, daily accrual postings to `5000` with per-date
idempotency, the scheduled accrual path, and audit rows for money movements and failed logins.

## API

Base path `/api/v1`. Errors are RFC 9457 problem responses with a stable `code` field.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/health` | Liveness — `{"status":"ok"}` |
| GET | `/auth/status` | Whether auth is required and who is signed in |
| POST | `/auth/login` | Sign in with `{username, password}`, sets the session cookie |
| POST | `/auth/logout` | Revoke the current session and clear the cookie |
| GET | `/auth/verify` | Verify the session cookie (401 if absent/expired) |
| POST | `/auth/change-password` | Change own password `{currentPassword, newPassword}` |
| GET/POST | `/users` | List / create operators (ADMIN) |
| GET/PATCH | `/users/{id}` | Get / update role, enabled, or reset password (ADMIN) |
| GET | `/audit-logs?limit=100` | Recent audit rows (ADMIN or AUDITOR) |
| POST | `/customers` | Create a customer |
| GET | `/customers` | List customers |
| GET | `/customers/{id}` | Get a customer |
| POST | `/accounts` | Open an account (also creates its GL sub-account) |
| GET | `/accounts/{id}` | Account + current balance |
| GET | `/accounts` | List all accounts (optional `?customerId=`) |
| GET | `/accounts/{id}/statement` | Ledger-derived statement with running balance, held amount and available balance |
| POST | `/accounts/{id}/freeze` | Freeze an `ACTIVE` account `{reason}` |
| POST | `/accounts/{id}/unfreeze` | Unfreeze a `FROZEN` account `{reason}` |
| POST | `/accounts/{id}/dormant` | Mark an `ACTIVE` account `DORMANT` `{reason}` |
| POST | `/accounts/{id}/reactivate` | Reactivate a `DORMANT` account `{reason}` |
| POST | `/accounts/{id}/close` | Close a zero-balance account with no active holds `{reason}` |
| PATCH | `/accounts/{id}/interest-rate` | Set annual savings rate in percent `{annualRatePercent}` (0–100, up to 4 decimals) |
| GET | `/accounts/{id}/holds` | List holds on an account (newest first) |
| POST | `/accounts/{id}/holds` | Place a hold `{amount, reason}` against available balance |
| POST | `/holds/{holdId}/release` | Release an active hold `{reason?}` |
| POST | `/accounts/{id}/deposits` | Deposit cash |
| POST | `/accounts/{id}/withdrawals` | Withdraw cash against available balance (409 if insufficient) |
| POST | `/accounts/{id}/adjustments` | Manual credit or debit adjustment `{direction, amount, reasonCode, description?}` |
| POST | `/accounts/{id}/fees` | Charge a fee against available balance `{amount, description?}` (credits `4000`) |
| POST | `/transfers` | Transfer between accounts, optional `Idempotency-Key` header |
| GET | `/gl/accounts` | Chart of accounts |
| GET | `/journal-entries?limit=50` | Recent journal entries with their lines and reversal links |
| GET | `/journal-entries/{id}` | One journal entry with lines and reversal links |
| POST | `/journal-entries/{id}/reverse` | Post an opposite `REVERSAL` entry `{reasonCode, description?}` |
| GET | `/reports/trial-balance` | Trial balance with `balanced` flag |
| GET | `/interest/accruals?limit=100` | List daily interest accrual postings (optional `?accountId=`) |
| POST | `/interest/accruals` | Run daily savings interest accrual for a UTC date `{date?}` (defaults to today) |

### Walkthrough

```powershell
# 0. Sign in (cookie kept in cookies.txt)
curl.exe -s -c cookies.txt -X POST http://localhost:8080/api/v1/auth/login `
  -H "Content-Type: application/json" `
  -d '{"username":"admin","password":"admin"}'

# 1. Customer
curl.exe -s -b cookies.txt -X POST http://localhost:8080/api/v1/customers `
  -H "Content-Type: application/json" `
  -d '{"firstName":"Asha","lastName":"Rao","email":"asha@example.com"}'

# 2. Open an account (copy the customer id from above)
curl.exe -s -b cookies.txt -X POST http://localhost:8080/api/v1/accounts `
  -H "Content-Type: application/json" `
  -d '{"customerId":"<customer-id>","type":"CHECKING","currency":"INR"}'

# 3. Deposit 500.25
curl.exe -s -b cookies.txt -X POST http://localhost:8080/api/v1/accounts/<account-id>/deposits `
  -H "Content-Type: application/json" `
  -d '{"amount":500.25,"description":"cash deposit"}'

# 4. Withdraw 100
curl.exe -s -b cookies.txt -X POST http://localhost:8080/api/v1/accounts/<account-id>/withdrawals `
  -H "Content-Type: application/json" -d '{"amount":100}'

# 5. Reverse the withdrawal (opposite journal entry with a reason code)
curl.exe -s -b cookies.txt -X POST http://localhost:8080/api/v1/journal-entries/<entry-id>/reverse `
  -H "Content-Type: application/json" `
  -d '{"reasonCode":"WRONG_AMOUNT","description":"ATM dispensed a different amount"}'

# 6. Manual adjustment against GL 1990 Adjustment Suspense
curl.exe -s -b cookies.txt -X POST http://localhost:8080/api/v1/accounts/<account-id>/adjustments `
  -H "Content-Type: application/json" `
  -d '{"direction":"CREDIT","amount":25.50,"reasonCode":"CUSTOMER_REQUEST","description":"goodwill correction"}'

# 7. Statement and trial balance
curl.exe -s -b cookies.txt http://localhost:8080/api/v1/accounts/<account-id>/statement
curl.exe -s -b cookies.txt http://localhost:8080/api/v1/reports/trial-balance
```

Deposit posts `DEBIT 1000 Cash / CREDIT <account GL>`; withdrawal posts the reverse;
a transfer posts `DEBIT from / CREDIT to`. The trial balance therefore always balances.

**Reversals and manual adjustments** never edit or delete history:

- `POST /journal-entries/{id}/reverse` locks the original entry, mirrors every line (debit ↔ credit)
  into a new `REVERSAL` entry with a new `REV-…` reference, stores `reversal_of_entry_id` and the
  `reasonCode`, and records a `REVERSAL` audit row. An entry can be reversed at most once and a
  reversal cannot itself be reversed (409 `ENTRY_ALREADY_REVERSED` / `CANNOT_REVERSE_REVERSAL`).
  Reversals always mirror the original even if that takes a customer account negative after funds
  were spent.
- `POST /accounts/{id}/adjustments` posts an `ADJUSTMENT` entry against `1990 Adjustment Suspense`.
  `CREDIT` increases the customer deposit liability (`DEBIT 1990 / CREDIT <account GL>`); `DEBIT`
  reduces it (`DEBIT <account GL> / CREDIT 1990`) and returns 409 `INSUFFICIENT_FUNDS` if the
  balance cannot cover it. Both directions require a reason code and write an `ADJUSTMENT` audit row.
- Reason codes: `DUPLICATE_POSTING`, `WRONG_AMOUNT`, `WRONG_ACCOUNT`, `CUSTOMER_REQUEST`,
  `SYSTEM_ERROR`, `FRAUD_SUSPECTED`, `OTHER` (unknown values return 400 `INVALID_REASON_CODE`).
  Journal-entry responses include `reasonCode`, `reversalOfEntryId`, `reversedByEntryId` and
  `reversedByReference` so the console can show reversal links.

**Account lifecycle and holds** separate ledger balance from spendable funds:

- Statuses are `ACTIVE`, `FROZEN`, `DORMANT` and terminal `CLOSED`. Transitions are
  `ACTIVE -> FROZEN|DORMANT|CLOSED`, `FROZEN -> ACTIVE|CLOSED`, `DORMANT -> ACTIVE|CLOSED`
  and every transition needs a reason. Invalid transitions return 409 `INVALID_ACCOUNT_STATUS`
  and closing twice returns 409 `ACCOUNT_ALREADY_CLOSED`. Every status change writes an audit
  row (`ACCOUNT_FROZEN`, `ACCOUNT_UNFROZEN`, `ACCOUNT_MARKED_DORMANT`, `ACCOUNT_REACTIVATED`,
  `ACCOUNT_CLOSED`).
- Only `ACTIVE` accounts accept deposits, withdrawals, transfers, adjustments, holds and
  reversals; other statuses return 409 `ACCOUNT_NOT_ACTIVE`. Closing requires no active holds
  (409 `ACTIVE_HOLDS_EXIST`) and a zero ledger balance (409 `ACCOUNT_BALANCE_NOT_ZERO`).
  Closing is terminal and rejects all later movements and status changes.
- Holds reserve funds without posting a journal entry: `availableBalance = balance - sum(active
  holds)`. Account views and statements expose `balance`, `heldAmount` and `availableBalance`.
  Withdrawals, outgoing transfers, debit adjustments and new holds test available balance and
  return 409 `INSUFFICIENT_FUNDS` when it is too low. Holds lock the account row, so they
  serialize with postings; releasing a hold is one-way (409 `HOLD_ALREADY_RELEASED` on retry).
  Audit actions are `HOLD_PLACED` and `HOLD_RELEASED`.

**Fees and interest accrual** post through the same balanced journal, never by editing balances:

- `POST /accounts/{id}/fees` charges an `ACTIVE` account (`FEE-…` reference): `DEBIT` the customer
  deposit GL / `CREDIT 4000 Fee Income`. It checks available balance (so active holds reserve
  funds) and returns 409 `INSUFFICIENT_FUNDS` or `ACCOUNT_NOT_ACTIVE` when it cannot post. A fee
  can be reversed like any other non-reversal entry. Audit action: `FEE`.
- `PATCH /accounts/{id}/interest-rate` sets `annualRatePercent` (0–100, up to 4 decimals) on a
  `SAVINGS` account; other account types return 409 `INTEREST_NOT_APPLICABLE`. Audit action:
  `INTEREST_RATE_CHANGED`. Account views expose `interestRate`; existing accounts default to
  `0.0000`, so a deploy posts no interest until a rate is set.
- Daily accrual applies to `ACTIVE` savings accounts with a positive rate and positive balance:
  `interest = balance × rate ÷ 36500`, rounded `HALF_UP` to two decimals. Amounts that round to
  `0.00` are skipped. Each accrual posts an `INTEREST_ACCRUAL` entry (`INT-…` reference):
  `DEBIT 5000 Interest Expense / CREDIT customer deposit GL`. The `interest_accruals` table has a
  unique `(account_id, accrual_date)` constraint, so retries and concurrent runs cannot double-post.
  `POST /interest/accruals` runs (or backfills) a UTC date and returns a summary
  (`accrualDate`, `accountsEvaluated`, `accountsAccrued`, `accountsSkipped`, `totalAccrued`,
  `accruals`); future dates return 400 `FUTURE_ACCRUAL_DATE`. Audit action: `INTEREST_ACCRUAL`.
- The scheduler runs the same job at `00:05 UTC` daily (`app.interest.accrual.cron`, enabled by
  default; set `INTEREST_ACCRUAL_ENABLED=false` to disable). With no signed-in operator the audit
  actor is `system`. On Render's free tier the service can sleep through the scheduled time, so
  the console's **Run accrual** button / manual endpoint can be used after it wakes.

## The console

| Route | What it does |
| --- | --- |
| `#/overview` | Deposits total, ledger integrity, recent postings, quick actions |
| `#/accounts` | Searchable account list; open an account inline |
| `#/accounts/{id}` | Account hero with balance/available/held, statement, deposit/withdraw/adjust actions, holds, fees & interest controls, lifecycle controls |
| `#/transfer` | Transfer form with an `Idempotency-Key`, then a "Replay same key" proof |
| `#/customers` | Customers, their accounts, create customer / open account |
| `#/ledger` | Journal entries with expandable lines, reason codes, reversal links and reverse/void action, plus the GL chart |
| `#/reports` | Trial balance with debit/credit totals and JSON download, plus interest accrual history and manual run |
| `#/api` | Live health JSON and the endpoint index |

- **Zero build.** Plain HTML/CSS/JS in `src/main/resources/static`, hash routing, no bundler.
- **Operator session.** The sidebar shows the signed-in username and role; sign-out revokes the
  server-side session. Sessions last 12 hours by default (`SESSION_TTL_HOURS`).
- **Real data only.** Every screen reads `/api/v1`; "Seed demo ledger" creates two customers,
  two funded accounts, and a transfer through the public API.
- **Design language** after `vercel.com/DESIGN.md` (saved as `DESIGN.md`): ink-black canvas,
  one hero-scale mesh gradient, hairline rings, stacked shadows, Inter + a mono technical layer.
  Dark is the default theme; the sidebar toggle switches to the light surface set.
- **Accessibility.** Semantic landmarks, focus-visible rings, table rows reachable by keyboard,
  `prefers-reduced-motion` respected, dialogs dismiss on Escape/backdrop.

## Deploy for free (Render + Neon)

Free hosting sleeps after ~15 minutes idle; the first request then takes up to a minute to wake
the JVM. `render.yaml` describes the whole setup.

1. **Database — Neon** (free, no card): create a project and copy the connection string
   (`postgresql://user:password@host/db?sslmode=require`). The app accepts that URI directly in
   `DB_URL`, or a `jdbc:postgresql://...` URL; TLS is added automatically for remote hosts.
2. **Host — Render** (free, no card): push this repo to GitHub, then **New → Blueprint**, pick the
   repo and apply `render.yaml`. Paste `DB_URL`, `DB_USER`, `DB_PASSWORD` (optional when the URI
   contains them). The first ADMIN is seeded on first start from `APP_USER` / `APP_PASSWORD`
   (defaults `admin` / `admin`); change `APP_PASSWORD` in the service's Environment settings
   before the first deploy, then create TELLER / AUDITOR operators through `/api/v1/users`.
3. Render builds the `Dockerfile` (which activates the `postgres` profile), checks
   `/api/v1/health` and serves the console at `https://<service-name>.onrender.com`.
4. Pushes to `main` are deployed automatically once the `ci` workflow passes: the `deploy` job
   calls the Render API using the repository secret `RENDER_API_KEY` and variable
   `RENDER_SERVICE_ID`.

The container sets `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70 -XX:+UseSerialGC` so it fits the
512 MB free instance, and listens on `$PORT` (`server.port=${PORT:8080}`).

## Windows desktop app (`desktop/`)

A Tauri 2 shell (native window, ~1 MB plus a tiny installer, uses the WebView2 runtime that ships
with Windows 10/11). It is a thin client for the hosted backend:

- `desktop/ui/index.html` is a splash screen that shows *Connecting / Waking the server* while it
  polls `BACKEND_URL/api/v1/health`, so Render's cold start is hidden; once healthy it opens the
  console in the same window, where you sign in with the operator credentials. If the server does
  not answer within 2½ minutes it offers **Try again**.
- `BACKEND_URL` is baked in at build time by `.github/workflows/desktop.yml`, from the repository
  variable `BACKEND_URL` (defaults to `https://aastha-banking.onrender.com`).
- Build in GitHub: **Actions → desktop → Run workflow**, then download the
  `aastha-banking-windows-x64` artifact and run the NSIS installer (`Aastha Banking_0.1.0_x64-setup.exe`).
  Per-user install, no admin prompt; the installer is unsigned, so SmartScreen asks for
  *More info → Run anyway* once.
- Build locally (needs Rust + MSVC build tools + Node): `cd desktop; npm ci; npm run build`.

## Project layout

```
src/main/java/com/aastha/banking
├── account/   account opening, balances, statements
├── audit/     append-only audit trail + read API
├── auth/      users, roles, cookie sessions, login/logout/change-password
├── common/    API errors, problem responses, GL codes
├── config/    clock, security filter chain, embedded PostgreSQL (local profile)
├── customer/  customer CRUD
├── health/    GET /api/v1/health
├── interest/  daily savings interest accrual + scheduler
├── ledger/    GL chart, journal, deposits, withdrawals, transfers, reversals, adjustments, fees, idempotency
└── report/    trial balance
src/main/resources/db/migration   Flyway schema, chart of accounts, users + audit log, reversals + adjustments, lifecycle + holds, fees + interest accruals
src/main/resources/static         zero-build console (index.html, assets/app.css, app.js)
desktop/                          Tauri shell for the Windows app (splash page, icons, config)
Dockerfile, render.yaml           container image + free Render blueprint
```

## Roadmap

- [x] Hello API
- [x] PostgreSQL connection + first Flyway migration
- [x] Customers table + repository + GET/POST endpoints
- [x] Accounts table + open-account endpoint
- [x] GL chart + journal + deposit endpoint
- [x] Withdraw + trial balance
- [x] Transfer + row locks + idempotency
- [x] Tests + CI + deployment (Dockerfile, compose, GitHub Actions)
- [x] Operator console (overview, accounts, transfer, customers, ledger, trial balance, API)
- [x] Phase 1a: DB users + roles (ADMIN/TELLER/AUDITOR), cookie sessions, audit trail
- [x] Phase 2a: reversals/voids and manual adjustments with reason codes
- [x] Phase 2b: freeze/unfreeze/dormant/close lifecycle and available-balance holds
- [x] Phase 2c: fee postings, savings interest rates and daily accrual scheduler
- [ ] Phase 1b: 2FA, lockout, password reset, user management UI
- [ ] Phase 2d: limits/role-aware controls, search/pagination/filter, statements, richer reports
- [ ] Loans and cards

### Sensible next increments

1. **Transaction limits and role-aware controls** — per-transaction and daily limits, plus UI hiding of actions a role cannot perform.
2. **Statements and reports** — CSV/PDF account statements, filters and pagination, richer revenue/interest reports.
3. **Reconciliation** — a daily job comparing `2000` control total to the sum of customer sub-accounts.
4. **Phase 1b auth hardening** — 2FA, login lockout, password reset, users/audit screens in the console.
5. **Observability and load tests** — Actuator health/metrics, structured logs, request ids, sustained concurrency tests.
