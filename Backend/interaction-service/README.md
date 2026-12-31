> **Version intégrée sur master** — Suivre le [guide Docker Compose](../../README.md) pour la démonstration. Les notes d’atelier ci-dessous décrivent les étapes historiques du service. La Gateway commune écoute sur 8080 et Angular sur 4200. Les requêtes métier exigent un JWT Keycloak.

# interaction-service — MS6 (shared)

Shared AutoWorld service for messaging, payments, reviews, notifications and moderation.
It is written in **Node.js + Express** on purpose: the workshop requires the shared service to
use a different technology from the Spring Boot services.

| Item          | Value                                   |
|---------------|-----------------------------------------|
| Port          | 8086 (second instance: 8096)            |
| Database      | MySQL `interaction_db` (created at startup if missing) |
| Name in Eureka| `INTERACTION-SERVICE`                   |
| Stack         | Node.js 18+, Express, Sequelize, eureka-js-client, amqplib (RabbitMQ) |

**Status:** the five modules are implemented. Each one has its README; the workshop notifications are one file:

| Module | What it does | With |
|--------|--------------|------|
| [Messagerie](src/modules/messagerie/README.md) | Conversations between a buyer and a seller; system messages for offers and sales | MS1 (REST and RabbitMQ) |
| [Paiements](src/modules/paiements/README.md) | Payment of a rental booking or of a parts order, deposit, refund | MS2 and MS4 (OpenFeign callers, RabbitMQ) |
| [Avis](src/modules/avis/README.md) | Reviews of a garage after a completed repair | MS3 (REST), MS5 (RabbitMQ) |
| [Notifications](src/modules/notifications/README.md) | One notification per recipient for the events of MS1, MS2, MS3, MS4 and of the moderation | RabbitMQ only |
| [Modération](src/modules/moderation/README.md) | Reports of listings, decision of the administrator, statistics of the service | MS1 (REST), MS1 and MS4 (RabbitMQ) |
| Workshop notifications (`src/modules/repairNotifications.js`, Azmi Ghabi) | The events of MS3 kept for its customer: status of a repair, reminder and cancellation of an appointment. Read on `GET /api/interactions/notifications` | MS3 (RabbitMQ, and REST to learn who the caller is) |

MS6 reads no token. Behind the Gateway it trusts three headers, which the Gateway removes from the
client request and fills from the Keycloak token: `X-Profile-Id`, `X-User-Id` and `X-User-Roles`.

Shared pieces a module can reuse:

| File | Use |
|------|-----|
| `src/config/rabbitmq.js` | `startRabbit([setup])`: one RabbitMQ connection, reconnects every 5 s; each module passes a function that declares its queues and consumers. `consume(channel, {exchange, queue, keys, handler})` declares a durable queue and acknowledges; `publish(exchange, key, payload, headers)` answers `true` once the broker has confirmed the event (publisher confirms), `false` otherwise |
| `src/services/identity.js` | `caller(req)`, `requireProfile(req)`, `requireAdmin(req)`: who calls, from the headers set by the Gateway |
| `src/openapi.js` | OpenAPI 3 document of the whole service, served at `/v3/api-docs` and listed in the Swagger portal of the Gateway |
| `src/services/serviceDiscovery.js` | `resolveServiceUrl('VEHICLE-SALES-SERVICE')`: address of a Spring Boot service from Eureka (UP instances in turn) |
| `src/services/httpError.js` | `throw new HttpError(409, 'message')`: answered as `{ status, error, message }` by the error handler in `app.js` |

Models are created in the database at startup (`sequelize.sync()` in `server.js`).

## Module ownership

| Module        | Folder                      | Owner            |
|---------------|-----------------------------|------------------|
| Messagerie    | `src/modules/messagerie`    | Jawher Benjeddou |
| Paiements     | `src/modules/paiements`     | Jihen BJAOUI     |
| Avis          | `src/modules/avis`          | Azmi Ghabi       |
| Notifications | `src/modules/notifications` | Aziz Barhoumi    |
| Modération    | `src/modules/moderation`    | Nader Ayedi      |

## Install

```bash
cd Backend/interaction-service
npm install
```

Then copy `.env.example` to `.env` (Windows: `copy .env.example .env`, macOS / Linux:
`cp .env.example .env`). The defaults match XAMPP (user `root`, empty password). `.env` is not
committed.

| Variable       | Default                         | Meaning                              |
|----------------|---------------------------------|--------------------------------------|
| `PORT`         | `8086`                          | HTTP port of this instance           |
| `DB_HOST`      | `localhost`                     | MySQL host                           |
| `DB_PORT`      | `3306`                          | MySQL port                           |
| `DB_NAME`      | `interaction_db`                | database, created if missing         |
| `DB_USER`      | `root`                          | MySQL user                           |
| `DB_PASSWORD`  | empty                           | MySQL password                       |
| `EUREKA_HOSTS` | `localhost:8761,localhost:8762` | Eureka servers, comma separated      |
| `RABBITMQ_URL` | `amqp://guest:guest@localhost:5672` | RabbitMQ broker                  |
| `VEHICLE_SALES_URL` | empty (use Eureka)         | fixed address of MS1, optional       |
| `PARTS_URL`    | empty (use Eureka)              | fixed address of MS4, optional       |
| `RENTAL_URL`   | empty (use Eureka)              | fixed address of MS2, optional; from Eureka both instances are used in turn |
| `REPAIR_URL`   | `http://localhost:8083`         | address of MS3 (review of a repair, owner of the workshop notifications) |

## Run

Start MySQL and the two Eureka peers first (see [../eureka-server/README.md](../eureka-server/README.md)).

```bash
npm start      # node server.js
npm run dev    # nodemon, restarts on file change
```

The service appears as `INTERACTION-SERVICE` on http://localhost:8761/ and
http://localhost:8762/ within about 30 s. Stop it with Ctrl+C: it deregisters from Eureka before
exiting.

## Tests

```bash
npm test       # node --test, no database and no broker needed
```

19 tests: who calls according to the Gateway headers (`identity.js`), what a RabbitMQ consumer does
with a handled, failed or unreadable message, or when the connection drops before the
acknowledgement (`rabbitmq.js`, and the consumer of the workshop notifications), the OpenAPI document compared with the routes Express really
serves (a route added without its documentation fails the build), and the routing itself: a route
is answered only as it is written, because the Gateway decides who may call a path and names the
paths in lower case (`POST /api/payments/5/REFUND` must not reach the refund of MS2 and MS4).
On a running platform, `node scripts/verify.mjs` (repository root) checks the modules end to end.

## Run a second instance (port 8096)

Open a second terminal in the same folder. A variable set in the terminal overrides `.env`.

| Shell              | Command                         |
|--------------------|---------------------------------|
| Windows cmd        | `set PORT=8096&& npm start`     |
| Windows PowerShell | `$env:PORT=8096; npm start`     |
| macOS / Linux      | `PORT=8096 npm start`           |

Both dashboards then show two instances: `interaction-service:8086` and
`interaction-service:8096`.

## Endpoints

| Method | Path                      | Response                                                       |
|--------|---------------------------|----------------------------------------------------------------|
| GET    | `/api/interactions/hello` | `{"message":"Hello from interaction-service on port 8086"}`    |
| GET    | `/health`                 | `200 {"status":"UP"}`, or `503 {"status":"DOWN"}` if the database is unreachable |
| GET    | `/info`                   | name, version and description from `package.json`              |
| GET    | `/v3/api-docs`            | OpenAPI document of the service                                |
| *      | `/api/interactions/messagerie/...` | Messagerie module, see [its README](src/modules/messagerie/README.md) |
| *      | `/api/payments/...`       | Paiements module, see [its README](src/modules/paiements/README.md) |
| *      | `/api/reviews/...`        | Avis module, see [its README](src/modules/avis/README.md) |
| *      | `/api/notifications/...`  | Notifications module, see [its README](src/modules/notifications/README.md) |
| *      | `/api/reports/...`, `/api/admin/stats` | Modération module, see [its README](src/modules/moderation/README.md) |
| GET    | `/api/interactions/notifications` | Workshop notifications of the caller (MS3 says who the caller is) |

`/health` and `/info` play the role of `/actuator/health` and `/actuator/info`; they are the
health-check and status-page URLs sent to Eureka.

## Structure

```
server.js                  starts HTTP, creates the tables, registers with Eureka, starts RabbitMQ consumers
src/app.js                 Express app, the routes above, module routes, error handler
src/openapi.js             OpenAPI document of the service
src/config/env.js          reads .env
src/config/db.js           Sequelize connection, creates the database
src/config/rabbitmq.js     shared RabbitMQ connection
src/eureka/eurekaClient.js Eureka registration
src/services/              shared code: service discovery, HttpError, identity of the caller
src/modules/<module>/      one folder per member
```

## How the Eureka registration works

- `EUREKA_HOSTS` is turned into one URL per server (`http://<host>/eureka/apps/`).
- The client registers with the first server that answers and switches to the other one if it
  stops responding. The two servers replicate registrations to each other, so the service is
  visible on both dashboards.
- The instance id is `interaction-service:<port>`, so two instances never overwrite each other.
- The instance registers with the machine's IP address, like `prefer-ip-address=true` on the
  Spring Boot services. Set `INSTANCE_HOST` in `.env` to force another address.

## Troubleshooting

| Symptom | Fix |
|---------|-----|
| `/health` returns `DOWN` | MySQL is not running, or `DB_*` values are wrong. |
| `connect ECONNREFUSED ::1:3306` in the log | Node resolved `localhost` to IPv6. Set `DB_HOST=127.0.0.1` in `.env`. |
| `EADDRINUSE` | The port is already used; another instance is still running. |
| Not visible in Eureka | Check that the Eureka peers are running and that `EUREKA_HOSTS` is correct, then wait 30 s. |
| `npm install` reports vulnerabilities | Most come from `eureka-js-client`, which depends on the unmaintained `request` package. Avoid `npm audit fix --force`: it installs breaking major versions. |
