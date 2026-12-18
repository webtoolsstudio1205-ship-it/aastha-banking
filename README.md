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
port) so there is nothing to install. Flyway applies `V1__init.sql` and
`V2__chart_of_accounts.sql` on startup. Data is temporary and resets when the process ends.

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

### Operator sign-in

HTTP Basic protection is on by default for `/api/v1/**` with the credentials **`admin` / `admin`**;
`/api/v1/health` and the console stay public, and the console shows its own sign-in screen.
Override them with `APP_USER` / `APP_PASSWORD`, or set `APP_PASSWORD` to an empty value to turn
protection off (the integration tests do this).

```powershell
$env:APP_USER = "admin"
$env:APP_PASSWORD = "choose-a-password"
.\mvnw.cmd spring-boot:run
```

### Tests

```powershell
.\mvnw.cmd test
```

Tests start their own embedded PostgreSQL, boot the full app on a random port and drive it
over HTTP: deposits/withdrawals, insufficient funds, statement, transfer replay,
concurrent withdrawals, and a balanced trial balance.

## API

Base path `/api/v1`. Errors are RFC 9457 problem responses with a stable `code` field.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/health` | Liveness — `{"status":"ok"}` |
| POST | `/customers` | Create a customer |
| GET | `/customers` | List customers |
| GET | `/customers/{id}` | Get a customer |
| POST | `/accounts` | Open an account (also creates its GL sub-account) |
| GET | `/accounts/{id}` | Account + current balance |
| GET | `/accounts` | List all accounts (optional `?customerId=`) |
| GET | `/accounts/{id}/statement` | Ledger-derived statement with running balance |
| POST | `/accounts/{id}/deposits` | Deposit cash |
| POST | `/accounts/{id}/withdrawals` | Withdraw cash (409 if funds are insufficient) |
| POST | `/transfers` | Transfer between accounts, optional `Idempotency-Key` header |
| GET | `/gl/accounts` | Chart of accounts |
| GET | `/journal-entries?limit=50` | Recent journal entries with their lines |
| GET | `/reports/trial-balance` | Trial balance with `balanced` flag |

### Walkthrough

```powershell
# 1. Customer
curl.exe -s -X POST http://localhost:8080/api/v1/customers `
  -H "Content-Type: application/json" `
  -d '{"firstName":"Asha","lastName":"Rao","email":"asha@example.com"}'

# 2. Open an account (copy the customer id from above)
curl.exe -s -X POST http://localhost:8080/api/v1/accounts `
  -H "Content-Type: application/json" `
  -d '{"customerId":"<customer-id>","type":"CHECKING","currency":"INR"}'

# 3. Deposit 500.25
curl.exe -s -X POST http://localhost:8080/api/v1/accounts/<account-id>/deposits `
  -H "Content-Type: application/json" `
  -d '{"amount":500.25,"description":"cash deposit"}'

# 4. Withdraw 100
curl.exe -s -X POST http://localhost:8080/api/v1/accounts/<account-id>/withdrawals `
  -H "Content-Type: application/json" -d '{"amount":100}'

# 5. Statement and trial balance
curl.exe -s http://localhost:8080/api/v1/accounts/<account-id>/statement
curl.exe -s http://localhost:8080/api/v1/reports/trial-balance
```

Deposit posts `DEBIT 1000 Cash / CREDIT <account GL>`; withdrawal posts the reverse;
a transfer posts `DEBIT from / CREDIT to`. The trial balance therefore always balances.

## The console

| Route | What it does |
| --- | --- |
| `#/overview` | Deposits total, ledger integrity, recent postings, quick actions |
| `#/accounts` | Searchable account list; open an account inline |
| `#/accounts/{id}` | Account hero, statement with running balance, deposit/withdraw buttons |
| `#/transfer` | Transfer form with an `Idempotency-Key`, then a "Replay same key" proof |
| `#/customers` | Customers, their accounts, create customer / open account |
| `#/ledger` | Journal entries with expandable debit/credit lines, plus the GL chart |
| `#/reports` | Trial balance with debit/credit totals and a JSON download |
| `#/api` | Live health JSON and the endpoint index |

- **Zero build.** Plain HTML/CSS/JS in `src/main/resources/static`, hash routing, no bundler.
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
   contains them). Sign-in defaults to `admin` / `admin`; change `APP_USER` or `APP_PASSWORD` in
   the service's Environment settings (or in `render.yaml`) to use your own credentials.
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
├── common/    API errors, problem responses, GL codes
├── config/    clock + embedded PostgreSQL (local profile)
├── customer/  customer CRUD
├── health/    GET /api/v1/health
├── ledger/    GL chart, journal, deposits, withdrawals, transfers, idempotency
└── report/    trial balance
src/main/resources/db/migration   Flyway schema + chart of accounts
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
- [ ] Authentication, loans, and cards

### Sensible next increments

1. **Authentication** — Spring Security with per-customer access control; the API is currently unauthenticated.
2. **Fees and interest** — post to `4000` / `5000` through the same journal, never by editing balances.
3. **Reconciliation** — a daily job comparing `2000` control total to the sum of customer sub-accounts.
4. **Audit trail** — append-only journal (no updates/deletes) plus actor/request id on each entry.
5. **Observability** — Actuator health/metrics, structured logs, request ids.
6. **Load tests** — prove the lock ordering under sustained concurrent transfers.
