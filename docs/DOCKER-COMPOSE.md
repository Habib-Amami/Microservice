# Docker Compose demo stack

This is an **additive** alternative to the host-based `scripts/run-stack.sh`
flow. Everything the old script starts now also runs in containers, plus
tracing, metrics, logs and dashboards. The existing script and its runbook are
still valid.

## 1. What you get with one command

`docker compose up -d --build` starts:

| Group | Containers |
|---|---|
| Data | MySQL 8.4 (six databases, Flyway migrations on service startup) |
| Platform | Config Server, Eureka, API Gateway |
| Business | product, inventory, supplier, user, procurement, payment |
| UI | Angular app served by Nginx on port 4200, proxying `/api` to the Gateway |
| Tracing | Zipkin (spans posted to `/api/v2/spans`, UI on 9411) |
| Event store | Axon Server (gRPC on 8124, admin UI on 8024) for procurement CQRS |
| Metrics | Prometheus scraping all nine `/actuator/prometheus` endpoints |
| Logs | Loki + Promtail tailing the Docker JSON log files |
| Dashboards | Grafana with a pre-provisioned "Achat - microservices overview" dashboard |

SonarQube (with PostgreSQL) and Nexus are part of the default stack and start
with `scripts/compose-stack.sh up`.

**Image build:** both Dockerfiles are multistage. The Java image uses a Maven
builder and a small Alpine JRE runtime; the repackaged jar is exploded into
Spring Boot layers so a source change only invalidates the tiny application
layer, not the dependency layer. Only the selected module's POM and sources are
copied, Maven downloads go to a shared BuildKit cache, and `.dockerignore`
keeps `.git`, `.run` and `node_modules` out of the context. The Angular image
uses a Node builder and an Nginx runtime.

## 2. Before you start

1. The Compose stack publishes the same ports as the host script
   (`3307, 4200, 8080, 8082-8087, 8761, 8888`). Stop the old stack first:

   ```bash
   scripts/run-stack.sh stop
   docker stop stack-mysql 2>/dev/null || true
   ```

2. Linux only, for SonarQube's embedded Elasticsearch:

   ```bash
   sudo sysctl -w vm.max_map_count=262144
   ```

3. Optionally copy `.env.example` to `.env` to change passwords. Compose reads
   `.env` automatically; the file is gitignored.

## 3. Start, seed, stop

```bash
scripts/compose-stack.sh up       # = docker compose up -d --build
scripts/compose-stack.sh status   # = docker compose ps
scripts/compose-stack.sh seed     # loads the canonical demo dataset via :8080/api
scripts/compose-stack.sh urls     # prints all demo URLs
scripts/compose-stack.sh lb       # verify load balancing between 2 instances
scripts/compose-stack.sh down     # stop, keep named volumes
scripts/compose-stack.sh reset    # stop AND delete all data volumes
```

The first build downloads base images and Maven/npm dependencies; later builds
reuse the BuildKit caches. Wait until `docker compose ps` reports all services
`healthy` before seeding. If seeding reports empty collections, wait a few more
seconds for Eureka/load-balancer caches and rerun the seeder.

## 4. Demo URLs

| What | URL | Default credentials |
|---|---|---|
| Angular UI | <http://localhost:4200> | — |
| Gateway API | <http://localhost:8080/api/produits> | — |
| Eureka | <http://localhost:8761> | — |
| Swagger (all services) | <http://localhost:8080/swagger-ui.html> | — |
| Product Swagger | <http://localhost:8082/swagger-ui.html> | — |
| Inventory Swagger | <http://localhost:8083/swagger-ui.html> | — |
| Supplier Swagger | <http://localhost:8084/swagger-ui.html> | — |
| User Swagger | <http://localhost:8085/swagger-ui.html> | — |
| Procurement Swagger | <http://localhost:8086/swagger-ui.html> | — |
| Payment Swagger | <http://localhost:8087/swagger-ui.html> | — |
| Grafana | <http://localhost:3000> | `admin` / `admin` |
| Zipkin | <http://localhost:9411> | — |
| Axon Server | <http://localhost:8024> | — |
| Prometheus | <http://localhost:9090> | — |
| SonarQube | <http://localhost:9000> | `admin` / `admin` |
| Nexus | <http://localhost:8081> | `admin`, see below |
| MySQL | `localhost:3307` | `root` / `root` |

Set `GRAFANA_USER`, `GRAFANA_PASSWORD`, `DB_USERNAME`, `DB_PASSWORD` in `.env`
to change the defaults. Do not expose these ports outside your machine: this
is a development stack with development credentials.

### 4.1 Load-balancing test

The Gateway routes with `lb://<SERVICE>`, so Spring Cloud LoadBalancer spreads
requests across every instance registered in Eureka. To prove it, scale one
service and count the requests each replica actually serves:

```bash
scripts/compose-stack.sh lb                         # product-service x2, 20 GETs
scripts/compose-stack.sh lb --service inventory-service --requests 40
scripts/load-balance-check.sh --help                # all options
```

The helper stops the base stack, restarts it with the [`compose.lb.yml`](../compose.lb.yml)
overlay (which removes the fixed container names/host ports and enables Tomcat
access logs), scales the chosen service, waits for Eureka and for the Gateway
cache to refresh, then sends tagged GET requests through the Gateway. It counts
the tags in each replica's access log and fails unless at least two replicas
served traffic. By default it restores the normal single-instance stack; pass
`--keep` to leave the scaled stack running.

Observed result on this stack (2026-12-02, product-service, 20 requests):

```text
Eureka reports 2 registered instances.
  achat-product-service-1   10 request(s)
  achat-product-service-2   10 request(s)
PASS: traffic reached 2 distinct instances -> load balancing verified.
```

The base `compose.yaml` deliberately pins container names and host ports for a
stable demo, which is why scaling requires the overlay. The overlay needs Docker
Compose >= 2.24 for the `!reset` YAML tag.

### 4.2 Gateway rate limiting and idempotent writes

Every route has a `RequestRateLimiter` default filter. `ClientIpKeyResolver`
buckets by client IP and `InboundRateLimiter` uses a Resilience4j token bucket
configured in `config-repo/api-gateway.yml` (`gateway.rate-limit`, default 20
requests per 1s window; override the count with `GATEWAY_RATE_LIMIT`). A denied
request returns `429` with `X-RateLimit-Limit`, `X-RateLimit-Remaining` and
`Retry-After`; allowed requests carry the first two headers. To reproduce the
check (run it just after a window boundary to avoid mixing two windows):

```bash
for i in $(seq 1 30); do
  curl -s -o /dev/null -w '%{http_code} ' http://localhost:8080/api/stocks
done
echo
```

Observed: 20 `200` followed by 10 `429` (after an earlier request had consumed
one token in the same window, 19 + 11). The gateway needs no Redis or Bucket4j
proxy manager for this.

The retried Product → Inventory assignment is idempotent: Product generates a
UUID `Idempotency-Key` and Inventory stores it in
`inventory_db.assignment_idempotency_keys` (Flyway V2, unique constraint). A
replayed key skips the write and projection push; reusing it for a different
product/stock returns `409`:

```bash
curl -i -X PUT http://localhost:8083/produits/1/stock/1 \
  -H 'Idempotency-Key: demo-key-123'   # first: 200, stores the key
curl -i -X PUT http://localhost:8083/produits/1/stock/1 \
  -H 'Idempotency-Key: demo-key-123'   # replay: 200, no new row
curl -i -X PUT http://localhost:8083/produits/1/stock/2 \
  -H 'Idempotency-Key: demo-key-123'   # conflict: 409
```

### 4.3 Payment settlement correctness

Settlement writes are capped by the invoice's outstanding balance and can be
made idempotent with an optional `Idempotency-Key`. `DELETE` is a soft reversal,
and revenue/reconciliation exclude reversed settlements and archived invoices.
`GET /internal/v1/settlements/reconciliation` is internal-only; call
payment-service directly because the gateway rejects `/api/internal/**`.

```bash
API=http://localhost:8080/api
PAY=http://localhost:8087

# invoice 2 has 14.5 outstanding in the seeded dataset
CREATED=$(curl -s -XPOST $API/reglements -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: demo-settle-1' \
  -d '{"montantPaye":10,"montantRestant":4.5,"payee":false,"dateReglement":"2025-02-11","factureId":2}')
echo "$CREATED"
# replay: 200 with the same id; a different payload under the same key: 409
# paying more than 14.5: 409
SID=$(echo "$CREATED" | jq -r '.idReglement')
curl -s -o /dev/null -w 'reverse -> %{http_code}\n' -XDELETE $API/reglements/$SID
curl -s "$API/reglements?includeReversed=true"
curl -s "$PAY/internal/v1/settlements/reconciliation?startDate=2025-01-01&endDate=2025-12-31"
```

Observed on the pristine seed: revenue `87.5`, recovery rate `85.78432`,
reconciliation `102.0` invoiced / `87.5` settled / `14.5` outstanding. Archiving
invoice 1 through `PUT /api/facture/cancel-facture/1` drops revenue to `35.0`
and the reconciliation invoice total to `49.5`.

### 4.4 Axon Server state

Axon Server stores its control DB, event/snapshot segments and raft log in the
named volumes `achat_axon-server-data`, `achat_axon-server-events` and
`achat_axon-server-log` (mounted at `/axonserver/data`, `/axonserver/events`
and `/axonserver/log`). `scripts/compose-stack.sh down` preserves them;
`reset` deletes them. The `default` context is non-DCB, so the `/v2/backup`
endpoint does not apply. Backup, restore, replay, retention and schema-evolution
procedures are in [docs/AXON-OPERATIONS.md](AXON-OPERATIONS.md).

### 4.5 End-to-end smoke test

`scripts/smoke.sh` (also `scripts/compose-stack.sh smoke`) checks a running
stack in one command and exits non-zero on the first mismatch. It verifies the
gateway health and readiness, the pristine seed baseline, the 19 routed reads
and three expected `404`s, both reconciliation endpoints, the settlement flow
(idempotent create/replay/conflict, balance cap, soft reversal, active-only
lists) and the CQRS create/query/archive flow.

```bash
scripts/compose-stack.sh smoke            # full run
scripts/compose-stack.sh smoke --keep     # keep the rows the test creates
scripts/compose-stack.sh smoke --skip-cqrs
scripts/smoke.sh --help
```

The script removes its settlement and CQRS projection rows through MySQL at the
end, so the pristine seed survives and the script can run repeatedly. It
expects the demo seed; if the baseline check fails, reset and reseed first:

```bash
scripts/compose-stack.sh reset && scripts/compose-stack.sh up && scripts/compose-stack.sh seed
```

## 5. Tracing, metrics and logs demo

1. Generate traffic: open the UI at <http://localhost:4200>, click through the
   product/stock/invoice screens, or run a few API calls:

   ```bash
   for i in $(seq 1 20); do curl -s -o /dev/null http://localhost:8080/api/produits; done
   ```

2. **Grafana** — log in, open **Dashboards → Achat → Achat - microservices
   overview**. You get request rate by service, p95 latency, JVM heap, 5xx
   rate, status breakdown and the Loki log panel. The dashboard link in the
   header opens Zipkin.

3. **Zipkin** — choose a service (for example `api-gateway`) and click
   **Find Traces**. Spans propagate across the Gateway, Feign calls and the six
   services because `spring-boot-starter-zipkin` (Brave bridge + Zipkin
   reporter) is on every classpath and 100% sampling is enabled in Compose.

4. **Axon Server** — open <http://localhost:8024> to see the
   `procurement-service` client, its command handlers and the events produced
   by the CQRS endpoints (`POST /api/cqrs/factures`). Operational procedures
   are in [docs/AXON-OPERATIONS.md](AXON-OPERATIONS.md).

5. **Prometheus** — <http://localhost:9090/graph> and query
   `sum by (application) (rate(http_server_requests_seconds_count[1m]))` or
   `up{job="spring-boot"}`. All nine targets should be `UP`.

6. **Loki logs** — in the Grafana dashboard's log panel, filter by container ID
   or search for a request. Promtail reads
   `/var/lib/docker/containers/*/*-json.log`, so this works on a Linux Docker
   host; on Docker Desktop those files live inside the VM and a different log
   client (for example Grafana Alloy with the Docker service discovery) is
   needed.

Configuration lives in:

- `config-repo/application.yml` — shared actuator exposure, `application` metric
  tag, sampling and Zipkin endpoint (export is off by default for the host run).
- `services/procurement-service/src/main/resources/application.properties` — Axon Server
  connection settings (the host run uses the in-memory event store).
- `docker/prometheus.yml` — scrape targets.
- `docker/promtail-config.yml` — log discovery/parsing.
- `docker/grafana/` — datasources, dashboard provider and dashboard JSON.

## 6. SonarQube and Nexus

Both containers are part of the default stack:

```bash
scripts/compose-stack.sh up        # starts the app, observability and quality tools
```

SonarQube needs ~2 GB RAM and Nexus ~1.2 GB. On Linux, raise the Elasticsearch
map count before starting (see section 2).

- **SonarQube**: first login `admin`/`admin`, then change the password and
  generate a token under *My Account → Security*. Run the analysis:

  ```bash
  SONAR_TOKEN=<your-token> scripts/sonar-scan.sh
  ```

  The script analyses the nine leaf modules as projects `achat-<module>`
  (slashes in infrastructure module paths become dashes, e.g.
  `achat-infrastructure-config-server`).

- **Nexus**: on the first start the random admin password is in
  `/nexus-data/admin.password`:

  ```bash
  docker exec achat-nexus cat /nexus-data/admin.password
  ```

  Log in as `admin`, complete the wizard (including the EULA), then publish
  snapshots:

  ```bash
  NEXUS_USER=admin NEXUS_PASSWORD='<your-password>' scripts/publish-nexus.sh
  ```

  This packages each module and deploys it to the `maven-snapshots` hosted
  repository, including the `infrastructure` parent POM.

- **CI**: the `Quality` job always runs. It starts SonarQube and Nexus on the
  runner, bootstraps their credentials, runs the Sonar analysis and publishes
  snapshots to Nexus. No repository secrets or reachable external servers are
  required. To point the job at an existing instance instead, override
  `SONAR_URL` / `NEXUS_URL` and provide `SONAR_TOKEN` / `NEXUS_USER` /
  `NEXUS_PASSWORD`; the bootstrap steps are skipped when a token or password
  is already present.

  The ordinary CI jobs already enforce the build and tests, publish JaCoCo
  coverage (per-module artifacts plus a log summary), run frontend ESLint and
  Prettier checks, and run a separate CodeQL workflow for Java and
  JavaScript/TypeScript. Dependabot watches Maven, npm, GitHub Actions, Docker
  and Compose dependencies.

## 7. Troubleshooting

| Symptom | Check |
|---|---|
| Port already allocated | Stop the host stack (section 2) or change the published port in `compose.yaml` / `.env`. |
| A Java container is `unhealthy` | `docker compose logs -f <service>`; confirm Config Server and Eureka are healthy first. |
| Gateway returns 503 for a route | Wait for Eureka registration; `docker compose ps` and the Eureka dashboard show registration state. |
| No metrics in Grafana | `curl -s localhost:8080/actuator/prometheus | head` and check Prometheus → Status → Targets. |
| No logs in Loki | Confirm Promtail is running and can read `/var/lib/docker/containers` (rootless Docker and Docker Desktop need a different client). |
| No traces in Zipkin | `docker compose logs api-gateway | grep -i zipkin`; Compose sets `TRACING_EXPORT_ENABLED=true` and `ZIPKIN_ENDPOINT=http://zipkin:9411/api/v2/spans`. |
| SonarQube exits during startup | Set `vm.max_map_count=262144` and allow ~2 GB RAM. |
| Nexus deploy returns 401 | Use the password from `/nexus-data/admin.password` after completing the first-login wizard. |

## 8. Difference from `scripts/run-stack.sh`

| | `scripts/run-stack.sh` | Docker Compose |
|---|---|---|
| MySQL | `stack-mysql` container on 3307 | `achat-mysql` container on 3307, named volume |
| Platform/services | Maven `spring-boot:run` on the host | Multi-stage images (`docker/Dockerfile.java`) |
| Frontend | `ng serve` on 4200 | Nginx-served production build on 4200 |
| Config | `config-repo/` relative path | read-only bind mount at `/config-repo` |
| Service URLs | `localhost` | container DNS names (`mysql`, `config-server`, …) |
| Observability | Prometheus endpoint only | Zipkin + Axon Server + Prometheus + Loki + Grafana |
