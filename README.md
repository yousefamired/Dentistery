# Dentistry clinic system

Clinic management for one dental clinic: staff accounts and roles, scheduling, patients, receipts,
tools and supplies, payroll and expenses. Arabic and English, works on computers and phones.

- Design: [docs/superpowers/specs/2026-12-21-dentistry-design.md](docs/superpowers/specs/2026-12-21-dentistry-design.md)
- Architecture diagrams: [docs/architecture/](docs/architecture/README.md)
- Why things are the way they are: [docs/decisions/](docs/decisions/)
- Plan and step-by-step road for the backend: [docs/guide/](docs/guide/) (open the files in a browser)
- Early slides and the first design, kept as history: [docs/archive/](docs/archive/README.md)
- **A finished backend to learn from, or to deliver:** [backend-complete/](backend-complete/README.md)

**Built so far (stage 1):** login, users with several roles and grantable permissions, clinic settings,
Arabic/English with right-to-left layout, installable on phones (PWA), Docker package. The frontend has all
pages; most of them wait for their backend module.

## Run it (the way the clinic will)

Needs only [Docker Desktop](https://www.docker.com/products/docker-desktop/), running.

```powershell
cd deploy
copy .env.example .env
notepad .env          # change every password
docker compose up -d --build
```

Open <https://localhost>, accept the local certificate warning, and log in with `ADMIN_USERNAME` /
`ADMIN_PASSWORD` from `.env`. That first admin is created only when the database has no users.

```powershell
docker compose ps                 # db and backend "healthy", web "running"
docker compose logs -f backend    # backend log
docker compose down               # stop (data is kept in the dbdata volume)
```

For phones on the clinic Wi-Fi, set `SITE_ADDRESS` in `.env` to the PC's IP (for example
`192.168.1.20`) and open `https://192.168.1.20`. Phones will warn about the certificate: how to handle
HTTPS and daily backups during the trial are still open decisions (design §10).

## Develop

Needs JDK 25, Node.js LTS and Docker Desktop.

**Database** (PostgreSQL 18 on port 5432; stop any other local PostgreSQL first, or change the port
in the file and `DB_URL`):

```powershell
docker compose -f deploy/docker-compose.dev.yml up -d
```

**Backend** on <http://localhost:8080>:

```powershell
cd backend
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot"
$env:ADMIN_USERNAME = "admin"; $env:ADMIN_PASSWORD = "admin-password"
.\mvnw.cmd spring-boot:run
```

**Frontend** on <http://localhost:4200> (forwards `/api` to the backend):

```powershell
cd frontend
npm install
npm start
```

To see every page without a backend, with a made-up clinic: `npm run demo`. More in
[frontend/README.md](frontend/README.md).

**Tests**

```powershell
cd backend;  .\mvnw.cmd test        # needs Docker running (Testcontainers starts a real PostgreSQL)
cd frontend; npx ng test --watch=false
```

After `mvnw test`, UML component diagrams of the modules are written to
`backend/target/spring-modulith-docs` (`components.puml`, one `module-*.puml` per module).

## Project layout

```
backend/     Spring Boot app, one module per top-level package under com.dentistry
             (identity, settings, shared); a module's ".internal" package is private,
             checked by ModularityTests
backend-complete/  the finished backend, with a database of its own; see its README
frontend/    Angular app; translations in public/i18n/{ar,en}.json
deploy/      docker-compose.yml, Caddyfile, .env.example, docker-compose.dev.yml,
             docker-compose.complete.yml (runs backend-complete)
docs/        design, plans, architecture diagrams, decision records
```
