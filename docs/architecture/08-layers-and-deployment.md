# 8. Inside a module, and where it all runs

## 8.1 Layers inside one module (Stage 1 identity, exact)

Every module repeats the same shape. Requests flow **down**; nothing flows up except return values.

```mermaid
flowchart TB
    subgraph web["Web layer — HTTP in/out, no business rules"]
        C1[AuthController]
        C2[MeController]
        C3[UserAdminController]
    end
    subgraph app["Application layer — one method per use case, owns the transaction"]
        S1[AuthService]
        S2[UserAdminService]
        S3[SessionRevoker]
    end
    subgraph domain["Domain layer — the rules"]
        U[User]
        E[Role · Permission · Language]
    end
    subgraph data["Persistence layer"]
        R[UserRepository]
    end
    C1 --> S1
    C2 --> S1
    C3 --> S2
    S2 --> S3
    S1 & S2 --> U
    S1 & S2 --> R
    R --> DB[(PostgreSQL)]
```

| Layer | Knows about | Must NOT |
|---|---|---|
| Controller | HTTP, request/response records, validation annotations | contain `if` business rules, touch repositories |
| Service | use cases, transactions, other modules' public APIs | know about HTTP |
| Domain (`User`) | the business rules | know about Spring, HTTP or SQL |
| Repository | queries | contain rules |

**Test style per layer:** domain → fast plain unit tests (`UserTest`); service + controller →
integration tests with a real PostgreSQL in Docker (Testcontainers), because mocks of the database
hide the bugs that matter (constraints, transactions).

## 8.2 Deployment — trial on the clinic PC (decided)

```mermaid
flowchart LR
    subgraph clinic["Clinic"]
        subgraph wifi["Clinic Wi-Fi"]
            PC1["💻 Reception PC<br/>(browser)"]
            PH["📱 Dentist phone<br/>(installed PWA)"]
        end
        subgraph host["Clinic PC running Docker Compose"]
            Caddy["web: Caddy<br/>:443 HTTPS<br/>serves Angular,<br/>proxies /api"]
            BE["backend: Spring Boot<br/>:8080 (internal only)"]
            PG[("db: PostgreSQL 18<br/>(internal only)")]
        end
        BK[("Backup destination<br/>— decision pending")]
    end
    PC1 & PH -- HTTPS --> Caddy
    Caddy --> BE --> PG
    PG -. nightly backup .-> BK
```

## 8.3 Deployment — after the trial (one option, decision pending)

```mermaid
flowchart LR
    PH2["📱 Dentist at home"] -- HTTPS --> DNS["clinic-app.com"]
    PC2["💻 Clinic PCs"] -- HTTPS --> DNS
    DNS --> VPS
    subgraph VPS["Rented server (same Docker Compose package)"]
        Caddy2["Caddy + free certificate"] --> BE2["Spring Boot"] --> PG2[("PostgreSQL")]
    end
    PG2 -. nightly encrypted backup .-> S3[("Off-site storage")]
```

The **same package** runs in both: only `.env` values change (`SITE_ADDRESS`, passwords). Moving =
back up the database on the clinic PC → restore it on the server.
