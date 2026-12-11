# OpenWater · Open-Source Smart Water Platform

OpenWater is an open-source, modular-monolith platform for water utility operations, billing, and customer service.

It provides a practical baseline for water utilities and secondary development, with a modular Java backend and a Vue 3 frontend covering customer records, meter reading, tiered billing, manual payment collection, IC-card accounting, operations, and reporting.

> This delivery is intended for local demonstration, learning, and secondary development. Initial startup imports demo accounts and sample business data. WeChat Pay, Alipay, card readers, and SMS channels are not connected to real external providers. Do not expose a demo deployment directly to the public internet.

## Quick Start

Requirements:

- Docker Engine or Docker Desktop
- Docker Compose v2 with `up --wait` support
- Bash and `openssl` for first-time configuration on Linux/macOS/Git Bash

Run from the repository root.

### Windows PowerShell

```powershell
./scripts/start.ps1
```

### Linux, macOS, or Git Bash

```bash
bash scripts/start.sh
```

On first startup, the script creates a root `.env` file and generates random database passwords and a JWT secret. Existing `.env` settings are not overwritten. It then runs:

```bash
docker compose up --build -d --wait
```

The first build downloads dependencies and may take several minutes.

- Web application: <http://127.0.0.1:8088>
- Health check: <http://127.0.0.1:8088/actuator/health>
- Administrator: `admin / admin123`
- Restricted demo operator: `operator / 123456`

Random infrastructure passwords do not change demo account passwords. Change the default account passwords after the first login, and do not expose a deployment containing demo data publicly.

The default Compose project is `openwater` and includes `mysql`, `redis`, `backend`, and `frontend`. Only the frontend binds to `127.0.0.1:${WEB_PORT:-8088}`. Nginx proxies `/api` to the backend and serves `/actuator/health` for container health checks.

## Port and Service Management

Generate the `.env` file without starting services:

```powershell
./scripts/start.ps1 -InitOnly
```

```bash
bash scripts/start.sh --init-only
```

Edit `WEB_PORT` in `.env`, then start or reapply the configuration:

```bash
docker compose up -d --wait
```

Common lifecycle commands:

```bash
docker compose ps
docker compose stop
docker compose up -d --wait
```

`stop` preserves containers and volumes. For backup, upgrade, restore, and troubleshooting instructions, see [Deployment Guide](docs/deploy.md).

## Business Scope

| Domain | Module | Main Features |
|---|---|---|
| System | `module-system` | Users, roles, departments, menus, dictionaries, login, and audit logs |
| Assets | `module-asset` | Customer records, meter ledgers, meter changes, ownership transfer, and account cancellation |
| Metering | `module-metering` | Tiered water tariffs, meter readings, and anomaly detection |
| Billing | `module-billing` | Bill generation, settlement and rollback, and overdue payment notices |
| Payment | `module-payment` | Payment orders, manual payment confirmation, refunds, IC-card accounting, reconciliation, and Outbox compensation |
| Operations | `module-ops` | Alerts, repair work orders, inspections, and notices |
| Reporting | `module-report` | Monthly statistics, DMA water balance, and dashboards |

The frontend obtains the menu tree from the backend. Components are registered through a static route table, and `v-perms` controls button visibility. Final authorization is enforced by backend permission checks. The operations and reporting modules can be disabled through configuration.

## Capability Boundaries

- **Payment:** Manual confirmation and accounting demonstrations are supported. Real merchant checkout, signatures, verification, and settlement with WeChat Pay or Alipay are not integrated. Do not present this as a live online-payment service.
- **IC cards:** Software accounts and ledgers are provided, but no card-reader driver, hardware protocol, or physical-card integration is included.
- **Notifications:** There is no real SMS channel. System notifications and collection records must not be treated as proof of SMS delivery.
- **Deployment and data:** Flyway migrations are V1–V15. V14 automatically loads demo data and there is no separate production-only initialization mode. Demo accounts and business records are not removed automatically.
- **Organization model:** The platform targets one water utility with departmental RBAC. Tenant isolation for multiple utilities, production initialization separation, and external integrations are described in [ROADMAP.md](ROADMAP.md).

## Technology and Repository Layout

| Layer | Technology |
|---|---|
| Backend | Java 17, Spring Boot 3.2.10, MyBatis-Plus 3.5.7, Flyway |
| Storage | MySQL 8, Redis 7 |
| Frontend | Vue 3, TypeScript, Element Plus, Pinia, Vite |
| Security | Spring Security 6, JWT, backend method-level authorization |
| Deployment | Docker Compose v2, Nginx same-origin reverse proxy |

```text
openwater-server/       Backend Maven modular monolith: framework / modules / server
openwater-web/          Vue 3 frontend
scripts/                Startup, smoke-test, and source-release scripts
docker-compose.yml      Root four-service demonstration deployment
.env.example            Configuration template; the actual .env is untracked
docs/deploy.md          Deployment, backup, and troubleshooting
docs/dev.md             Local development, authorization, and migration conventions
```

The complete development repository may retain older systems and historical internal data. They are not part of the default runtime entry point or the source-release allowlist. Do not mix the legacy frontends or backends with the new database schema.

## Validation and Source Releases

The maintenance scripts require Node.js 22 or newer and do not require extra npm dependencies.

```bash
# Default smoke test: health, login, authorization, and module probes; no write workflow
node scripts/smoke.mjs --base-url http://127.0.0.1:8088

# Build a source package from the allowlist
node scripts/release.mjs
```

If account passwords have changed, pass them through environment variables rather than command-line arguments:

```bash
SMOKE_ADMIN_PASSWORD=<password> \
SMOKE_OPERATOR_PASSWORD=<password> \
node scripts/smoke.mjs --base-url http://127.0.0.1:8088
```

`--allow-writes` explicitly enables write workflows and is intended only for controlled test environments. The source artifact is written to `artifacts/openwater-source.tar.gz` and contains the new application, deployment files, documentation, license, collaboration files, scripts, and CI configuration. It excludes legacy systems, environment secrets, dependency directories, build output, and runtime data.

Backend test and frontend build commands are documented in [Development Guide](docs/dev.md). Use test reports and CI results from the actual commit you are reviewing; documentation does not treat historical test counts as evidence that a later commit passes.

## Documentation and Collaboration

- [Deployment Guide](docs/deploy.md)
- [Development Guide](docs/dev.md)
- [Contributing Guide](CONTRIBUTING.md)
- [Security Policy and Private Vulnerability Reporting](SECURITY.md)
- [Changelog](CHANGELOG.md)
- [Roadmap and Pending Features](ROADMAP.md)

## License

This project is licensed under the [MIT License](LICENSE).
