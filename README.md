# E-commerce Backend API

[![CI](https://github.com/doguscanavci/ecommerce-website-project-backend/actions/workflows/ci.yml/badge.svg)](https://github.com/doguscanavci/ecommerce-website-project-backend/actions/workflows/ci.yml)

A Spring Boot REST API for an e-commerce site: authentication, product catalog, saved addresses and cards, and order checkout. Built as the backend of the Workintech Full-Stack Bootcamp capstone project.

English | [Türkçe](README.tr.md)

## Live demo

- Frontend: https://e-commerce-website-project-kappa.vercel.app
- API: https://ecommerce-website-project-backend.onrender.com
- Frontend repository: https://github.com/doguscanavci/ecommerce-website-project-frontend

The API runs on Render's free tier and may sleep when idle, so the first request after a quiet period can be slow.

## Features

- JWT authentication (sign up, log in, token refresh)
- Saved addresses and saved cards per user (only the last 4 card digits are stored)
- Categories and products with filtering, sorting and pagination
- Order checkout: the total is calculated on the server, and stock is locked so concurrent orders cannot oversell
- Redis caching for `GET /categories` and `GET /products`; if Redis is unavailable, requests are answered from the database
- Database schema managed with Flyway migrations
- Unit and integration tests (Testcontainers), run on every push and pull request by GitHub Actions
- Docker image and a Docker Compose setup (database, Redis, backend, frontend)

## Tech stack

| Area | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 3.3.4 |
| Security | Spring Security 6.3.3, JJWT 0.12.6 (HS256) |
| Persistence | Spring Data JPA, Hibernate 6.5.3 |
| Database | PostgreSQL (Docker Compose and tests use 17) |
| Caching | Spring Cache, Spring Data Redis (Lettuce client), Redis 7 |
| Migrations | Flyway 10.10.0 |
| Build | Maven Wrapper (`mvnw`), Lombok |
| Testing | JUnit 5, Mockito, AssertJ, Testcontainers 1.21.4 (PostgreSQL and Redis) |
| Containers | Docker, Docker Compose |
| CI | GitHub Actions |

## Architecture

The code follows a layered structure: **controller → service → repository → entity**. Controllers only map HTTP requests to service calls; business rules (pricing, stock, ownership checks) live in the services.

```
src/main/java/com/bandage/ecommerce/
├── config/          SecurityConfig (security chain, CORS), CacheConfig, CacheErrorConfig,
│                    LoggingCacheErrorHandler, DataSeeder, ProductSeeder
├── controller/      Address, Auth, Category, CreditCard, Order, Product, Role
├── service/         Address, Auth, Category, CreditCard, Order, Product, Role
├── repository/      Spring Data JPA repositories
├── entity/          User, Role, Store, Address, CreditCard, Order, OrderItem,
│                    Product, ProductImage, Category
├── dto/
│   ├── request/     Request bodies (validated with Jakarta Bean Validation)
│   └── response/    Response bodies
├── security/        JwtUtil, JwtAuthFilter, CustomUserDetailsService,
│                    UserPrincipal, RestAuthenticationEntryPoint
└── exception/       ApiException, GlobalExceptionHandler

src/main/resources/
├── application.properties
├── db/migration/    Flyway migrations (V1–V4)
└── seed-data/       seed-data.json (initial categories and products)
```

- DTO field names are **snake_case** (for example `role_id`, `card_last4`, `order_date`) to match the frontend's API contract.
- Every error response has the same body: `{"message": "...", "status": 400}`. Unexpected errors return `500` with a generic message; internal details are not exposed.

### Caching (Redis)

Read-only catalog responses are cached in Redis with Spring Cache, in the service layer (`CategoryService`, `ProductService`):

| Cache | Endpoint | TTL | What is cached |
|---|---|---|---|
| `categories` | `GET /categories` | 10 minutes | The whole category list, under one key |
| `products` | `GET /products` | 60 seconds | One page of products, only for requests without `filter` (name search). Empty pages are not cached. |

- **Normalized keys:** the `products` key is built from the category, the resolved sort (`Sort`), the page number (offset ÷ page size, rounded down) and the page size, so equivalent requests share one entry. For example, the default request is stored as `bandage:products::call:ssellCount: DESC,id: ASC:p0:n25`.
- **Typed JSON:** values are stored as JSON of the response DTOs; no Java class names are written to Redis.
- **Fail-safe:** if Redis fails or does not answer within 500 ms, the error is logged as a single warning line and the request is answered from the database.
- **No eviction:** orders do not clear the cache. After an order, product lists can show stock and best-selling order up to 60 seconds old. `POST /order` always reads and locks stock in the database, so a stale list cannot cause overselling.
- Set `SPRING_CACHE_TYPE=none` to turn caching off.

Measured response times (server-side ms = curl `time_starttransfer` − `time_appconnect`):

| Endpoint | Without cache: avg / min | With Redis: avg / min |
|---|---|---|
| `GET /categories` | 729 / 496 | 292 / 212 |
| `GET /products?limit=25` | 872 / 795 | 311 / 221 |
| `GET /verify` (not cached, control) | 333 / 205 | 340 / 206 |

Conditions: measured from Istanbul on 17 December 2026, 10 requests per endpoint, against the live API on Render's free tier while it was awake. The cached endpoints were roughly 2.5–3 times faster, while the uncached control stayed the same. This is a small sample from a single day, not a benchmark.

## API reference

Authenticated endpoints expect a JWT in the `Authorization` header, either as `Bearer <token>` or as the raw token. Missing or invalid tokens get `401`.

### Auth and reference data

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/signup` | No | Body `{name, email, password, role_id, store?}`. Returns `201 {message}`. The `store` role requires `store` details. An email that is already registered returns `409`. Signing up with the admin role returns `400` "Bu rol ile kayıt olunamaz". |
| POST | `/login` | No | Body `{email, password}`. Returns `{token, name, email, role_id}`. Wrong credentials return `401`. |
| GET | `/verify` | Yes | Returns a fresh `{token, name, email, role_id}` for the current user. |
| GET | `/roles` | No | Roles that can be chosen at sign-up (`customer`, `store`). The admin role is not listed. |
| GET | `/categories` | No | `[{id, title, img, gender, rating, code}]` |

### Products

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/products` | No | Query parameters: `category` (category id), `filter` (search in product name), `sort` (`price` or `rating`, with `:asc` or `:desc`; default is best-selling first), `limit` (default 25, at most 100; larger values are silently capped at 100), `offset`. Returns `{products, total}`. Products with equal sort values are ordered by id, so pages are stable; images are ordered by their `index`. Cached for 60 seconds when `filter` is not used (see [Caching](#caching-redis)). |
| GET | `/products/{id}` | No | A single product. Unknown id returns `404`. |

### Addresses

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/user/address` | Yes | The current user's addresses. |
| POST | `/user/address` | Yes | Body `{title, name, surname, phone, city, district, neighborhood, address?}`. Returns `201`. |
| PUT | `/user/address` | Yes | Same body plus `id` (the id is sent in the body, not in the path). |
| DELETE | `/user/address/{id}` | Yes | Returns `{message}`. |

An address that does not exist and an address that belongs to another user both return the same `404`, so address ids cannot be probed.

### Cards

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/user/card` | Yes | `[{id, card_last4, expire_month, expire_year, name_on_card}]` |
| POST | `/user/card` | Yes | Body `{card_no, expire_month, expire_year, name_on_card}`. `card_no` must be 16 digits; only its last 4 digits are stored. Returns `201`. |
| PUT | `/user/card` | Yes | Same body plus `id`. If `card_no` is empty or missing, the stored last 4 digits are kept. |
| DELETE | `/user/card/{id}` | Yes | Returns `{message}`. |

Validation: `expire_month` 1–12, `expire_year` 2000–2100, and an expiry date in the past returns `400`. A card that does not exist and a card that belongs to another user both return the same `404`.

### Orders

| Method | Path | Auth | Description |
|---|---|---|---|
| GET | `/order` | Yes | The current user's orders, newest first: `{id, order_date, card_last4, card_name, card_expire_month, card_expire_year, price, products}`. `order_date` is ISO-8601 in UTC. |
| POST | `/order` | Yes | Body `{address_id, card_id, card_ccv, products: [{product_id, count, detail?}]}`. Returns `201` with the created order. |

How `POST /order` works:

- The address and the saved card must belong to the current user; otherwise `404` ("Adres bulunamadı" / "Kart bulunamadı").
- The card's expiry is checked; an expired card returns `400`.
- `card_ccv` must be 3 or 4 digits. It is only format-checked and is never stored or logged.
- The card's stored values (last 4 digits, name, expiry) are copied onto the order.
- The total is calculated on the server: sum of unit price × count, plus 29.99 shipping when the subtotal is below 150. A `price` sent by the client is ignored.
- Ordered products are locked with `SELECT ... FOR UPDATE` (in id order) before stock is checked and decremented, so concurrent orders cannot sell more than the available stock. Insufficient stock returns `409`.
- Unit prices are saved on each order item, so later price changes do not affect past orders.

## Getting started

### Prerequisites

- Docker and Docker Compose (for the Compose setup and for running the integration tests)
- Java 17 (to run or build without Docker)

### Configuration

Copy the example file and fill in your own values:

```bash
cp .env.example .env
```

On Windows PowerShell:

```powershell
Copy-Item .env.example .env
```

Generate a random value for `APP_JWT_SECRET` with:

```bash
openssl rand -base64 48
```

| Variable | Purpose |
|---|---|
| `POSTGRES_DB` | Database name |
| `POSTGRES_USER` | Database user |
| `POSTGRES_PASSWORD` | Database password (required by Docker Compose) |
| `APP_JWT_SECRET` | HS256 signing key; must be at least 32 bytes, otherwise the application refuses to start (required by Docker Compose) |
| `APP_CORS_ALLOWED_ORIGINS` | Comma-separated list of allowed frontend origins (default: `http://localhost:5173,http://localhost:3000`) |
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Database connection when the app does not use the local default (`localhost:5433`). Docker Compose sets them for the `backend` service from the `POSTGRES_*` values; set them yourself on a hosting platform. |
| `SPRING_JPA_SHOW_SQL` | Default `false`. Set to `true` to log SQL statements. |
| `REDIS_URL` | Redis connection (default: `redis://localhost:6379`). Docker Compose sets it for the `backend` service; a hosted Redis with TLS uses the `rediss://` form. |
| `SPRING_CACHE_TYPE` | Optional. Set to `none` to turn caching off. |

The `.env` file is ignored by Git and by the Docker build. Never commit real values.

### Run with Docker Compose

```bash
docker compose up --build
```

| Service | URL / port |
|---|---|
| `backend` | http://localhost:8080 |
| `frontend` | http://localhost:3000 (built from the frontend repository's `main` branch) |
| `db` | PostgreSQL 17 on `localhost:5433` |
| `redis` | Redis 7 (`redis:7-alpine`) on `localhost:6379`. Cache only: nothing is saved to disk and there is no volume, so it starts empty after a restart. |

The Compose project name is `bandage`, so the database volume is created as `bandage_pgdata`. A local database stored in a volume created under a different Compose project name is not migrated automatically, so the local database starts empty on the first run.

### Run locally without Docker for the backend

The default datasource is `jdbc:postgresql://localhost:5433/${POSTGRES_DB}`, which matches the Compose database, and the default Redis is `redis://localhost:6379`, which matches the Compose Redis. Start only the database and Redis, then the app:

```bash
docker compose up -d db redis
./mvnw spring-boot:run
```

Without Redis the app still works, because cache errors fall back to the database, but every cached request then waits for the Redis timeout. Set `SPRING_CACHE_TYPE=none` to skip Redis entirely.

Locally, the values in `.env` are loaded automatically (`spring.config.import=optional:file:.env[.properties]`).

## Database and migrations

The schema is managed by Flyway (`src/main/resources/db/migration`). Hibernate only validates the schema (`ddl-auto=validate`); it never changes it.

| Migration | What it does |
|---|---|
| `V1__baseline` | Initial schema (10 tables) |
| `V2__timestamps_to_timestamptz` | `orders.order_date` and `users.created_at` become `timestamp with time zone` (existing values treated as UTC) |
| `V3__card_numbers_to_last4` | Card number columns become `card_last4` (last 4 digits only). Irreversible: the other digits are deleted. |
| `V4__enable_row_level_security` | Enables row level security on the application tables (no policies), which blocks Supabase's public API roles. The backend connects as the table owner and is not affected. |

Never edit an applied migration; add a new `V<n>` file instead.

**Supabase note:** V4 does not change `flyway_schema_history`, because Flyway holds that table open on another connection and the migration would deadlock. After V4 has run, enable RLS on it manually (one-off) on Supabase, for example in the SQL editor:

```sql
ALTER TABLE public.flyway_schema_history ENABLE ROW LEVEL SECURITY;
```

Seed data on startup:

- `DataSeeder` creates the `customer`, `store` and `admin` roles if they are missing.
- `ProductSeeder` loads categories and products from `seed-data/seed-data.json` when there are no categories yet. Set `app.seed.products=false` to skip it (the tests do).

## Security

- Stateless JWT authentication (HS256, valid for 7 days); signature and expiry are verified on every request.
- Passwords are hashed with BCrypt.
- CORS allows only the origins in `APP_CORS_ALLOWED_ORIGINS`.
- Users can only read and change their own addresses, cards and orders; other users' records return `404`.
- Only the last 4 digits of a card number are stored; the CVV is never stored.
- Order totals are calculated on the server.
- Stock updates are protected by row locks.
- Row level security is enabled on the database tables (V4).

## Testing

```bash
./mvnw -B verify
```

Docker must be running: the integration tests start a PostgreSQL 17 container with Testcontainers and never connect to the database in `.env`. The test profile sets `spring.cache.type=none`, so tests do not need Redis; only the cache integration tests turn caching on, against a Redis 7 container or an unreachable port.

The suite has 114 tests:

| Test class | Tests | Type |
|---|---|---|
| `ApplicationStartupIntegrationTest` | 1 | Integration: applies all migrations and validates the schema |
| `OrderConcurrencyIntegrationTest` | 2 | Integration: concurrent orders never oversell stock |
| `CacheBehaviorIntegrationTest` | 5 | Integration (Redis container): repeated reads hit the database once; filtered and empty results are not cached; key format |
| `CacheFailSafeIntegrationTest` | 2 | Integration (Redis unreachable): requests are still answered from the database |
| `OrderServiceTest` | 16 | Unit (Mockito): pricing, shipping, stock, ownership, expiry |
| `CreditCardServiceTest` | 15 | Unit (Mockito): last 4 digits, update rules, ownership |
| `AddressServiceTest` | 2 | Unit (Mockito): ownership |
| `AuthServiceTest` | 2 | Unit (Mockito): sign-up, admin role blocked |
| `RoleServiceTest` | 1 | Unit (Mockito): admin role not listed |
| `ProductServiceTest` | 25 | Unit: page size limit, sort order (id as tie-breaker), cache key normalization |
| `ProductResponseTest` | 1 | Unit: product images ordered by `index` |
| `CacheSerializationTest` | 2 | Unit: cached DTOs round-trip as typed JSON without class names |
| `RequestValidationTest` | 32 | Request DTO validation |
| `JwtUtilTest` | 8 | Token creation and validation |

### Continuous integration

`.github/workflows/ci.yml` runs on every push and pull request to `main`: it sets up JDK 17 (Temurin, Maven cache) and runs `./mvnw -B verify`. If tests fail, the Surefire reports are uploaded as a build artifact. No secrets are needed.

## Deployment

The `Dockerfile` builds the app in two stages: a JDK 17 image compiles the jar, and a JRE 17 image runs it as a non-root user on port 8080, with the JVM heap sized from the container's memory limit (`-XX:MaxRAMPercentage=75.0`).

- **API:** runs on Render as a Docker service and is deployed automatically when changes are merged into `main`.
- **Database:** Supabase PostgreSQL. The app connects through Supabase's transaction pooler, which does not keep server-side prepared statements between queries, so `application.properties` sets `spring.datasource.hikari.data-source-properties.prepareThreshold=0` to turn them off in the JDBC driver.
- **Cache:** Render Key Value (free plan, Oregon), reached over Render's private network. The API service also runs in Oregon; its `REDIS_URL` points to the Key Value instance.
- **Region note:** the database (Supabase) is in Frankfurt, so every database query crosses from Oregon to Frankfurt; cache hits avoid that round trip.
- **Frontend:** published on Vercel.
- **CORS:** the live frontend address must be listed in `APP_CORS_ALLOWED_ORIGINS`; otherwise the browser blocks its requests with a CORS error.

## Known limitations

- Payment is simulated: there is no payment provider, and the CVV is only checked for format.
- Roles are labels only; there is no role-based authorization, and every authenticated user has the same permissions. The admin role cannot be chosen at sign-up.
- Stock locks have no timeout. Many simultaneous orders for the same product are processed one at a time.
- Any new code path that updates products must lock them in id order, like `POST /order` does; otherwise concurrent requests can deadlock.
- Migration V3 is irreversible: the first 12 digits of previously stored card numbers were permanently deleted.
- The shipping rule (29.99 below a 150 subtotal) also exists in the frontend. The backend's calculation is the one that counts; keep both in sync.
- Card expiry years are limited to 2000–2100.
- The live API may sleep when idle on Render's free tier (see [Live demo](#live-demo)); the first request after that is a slow cold start.
- The cache has no eviction: after an order, product lists can show stock and best-selling order up to 60 seconds old (the order itself always uses the database).
- The free Render Key Value instance has 25 MB of memory and no persistence; after a restart the cache starts empty.
- When Redis is down, each cache operation can wait up to the 500 ms timeout before falling back to the database. This delay has not been measured.

## Roadmap (planned)

These items are planned and not implemented yet:

- Cache eviction when products change (for example after an order)
- Role-based authorization
- A real payment provider
- Splitting into microservices with messaging (RabbitMQ or Kafka)
- Kubernetes deployment
- Monitoring with Prometheus and Grafana
- Deployment on AWS
