# Performance Testing (k6)

End-to-end HTTP performance tests for the Electronic Wallet backend.
Implemented in [k6](https://k6.io/) — a Go-based load testing tool with
JavaScript test scripts.

## Why k6 instead of JMH

JMH (Java Microbenchmark Harness) is for benchmarking **algorithmic / pure
computation** code (e.g. comparing two hashing implementations). Our wallet
backend is a **business HTTP API** whose performance is dominated by
network + DB + JVM behaviour, so we need an end-to-end load tester.

## Prerequisites

```bash
brew install k6
```

Make sure the backend is running and reachable at `BASE_URL`:

```bash
cd ..
docker-compose -f docker/docker-compose.yml --env-file .env up -d --build
```

Before running k6, seed dedicated perf users, accounts, balances, and account IDs:

```bash
bash scripts/seed-perf-data.sh
set -a && source target/perf.env && set +a
```

The seed script is idempotent. It registers users through the app API, then uses
the local MySQL container to set deterministic account balances and write k6
environment variables to `target/perf.env`.

| Username     | Password         | Used as         |
|--------------|------------------|-----------------|
| `perfuser_a` | `PerfTest@1234`  | sender (funded) |
| `perfuser_b` | `PerfTest@1234`  | recipient       |

Override via env vars before seeding: `PERF_USER_A`, `PERF_PASS_A`,
`PERF_USER_B`, `PERF_PASS_B`, `PERF_INITIAL_BALANCE`. Set `PERF_TX_PAGE_SIZE`
to tune the `/api/account/transactions?size=...` request size; it defaults to `20`.
The generated `target/perf.env` provides `BASE_URL`, `PERF_FROM_ACCOUNT_ID`, and
`PERF_TO_ACCOUNT_ID` for k6.

## Scripts

| File              | Purpose                                | Duration | Peak VUs |
|-------------------|----------------------------------------|----------|----------|
| `01-smoke.js`     | Sanity check: env + auth wired up      | 1 min    | 1        |
| `02-load.js`      | Steady-state SLO baseline              | 6 min    | 50       |
| `03-stress.js`    | Find the breaking point                | ~16 min  | 500      |
| `04-spike.js`     | Sudden burst & recovery                | ~5 min   | 1000     |

## Running

```bash
# Seed first — ALWAYS
bash scripts/seed-perf-data.sh
set -a && source target/perf.env && set +a

# Smoke first — ALWAYS
k6 run perf/01-smoke.js

# Then the actual scenarios
k6 run perf/02-load.js
k6 run perf/03-stress.js
k6 run perf/04-spike.js
```

### Save results

```bash
k6 run --summary-export target/k6-summary.json perf/02-load.js
k6 run --out json=target/k6-results.json perf/02-load.js
```

### Stream to Grafana / InfluxDB

```bash
k6 run --out influxdb=http://localhost:8086/k6 perf/02-load.js
```

## Reading the output

Focus on **percentiles, not averages** — averages hide the long tail that
real users experience.

| Metric              | Meaning                              | Wallet target  |
|---------------------|--------------------------------------|----------------|
| `http_req_duration` p95 | 95% of requests finished under X | < 500 ms       |
| `http_req_duration` p99 | 99% of requests finished under X | < 1 s          |
| `http_req_failed` rate  | Failed requests / total          | < 0.1%         |
| `iterations` per second | Throughput                       | depends        |
| `vus`               | Active virtual users right now       | —              |

## Server-side metrics (recommended)

While k6 measures **client-side**, scrape Prometheus from the server side
to correlate with JVM internals (GC pauses, thread pool, DB pool):

```
http://localhost:8080/actuator/prometheus
```

A simple Grafana dashboard panel for `http.server.requests` + JVM memory +
HikariCP pool will explain most "why is it slow?" mysteries. The k6 scenarios
also call `/api/account/transactions` on every iteration so the Redis-backed
transaction first-page cache is exercised under load.

## CI integration

In CI run the smoke test on every build, the load test nightly, and
stress/spike weekly (or on demand). Example GitHub Action snippet:

```yaml
- uses: grafana/setup-k6-action@v1
- run: bash scripts/seed-perf-data.sh
  env:
    BASE_URL: http://staging.internal:8080
- run: |
    set -a && source target/perf.env && set +a
    k6 run --quiet perf/01-smoke.js
```
