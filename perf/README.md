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
mvn spring-boot:run
```

Two test users must exist (the scripts attempt to register them on `setup`,
which is idempotent — existing-user errors are tolerated):

| Username     | Password         | Used as          |
|--------------|------------------|------------------|
| `perfuser_a` | `PerfTest@1234`  | sender (logged-in)|
| `perfuser_b` | `PerfTest@1234`  | recipient        |

Override via env vars: `PERF_USER_A`, `PERF_PASS_A`, `PERF_USER_B`, `PERF_PASS_B`.
The recipient account ID defaults to `2`; override with `PERF_TO_ACCOUNT_ID`.

## Scripts

| File              | Purpose                                | Duration | Peak VUs |
|-------------------|----------------------------------------|----------|----------|
| `01-smoke.js`     | Sanity check: env + auth wired up      | 1 min    | 1        |
| `02-load.js`      | Steady-state SLO baseline              | 6 min    | 50       |
| `03-stress.js`    | Find the breaking point                | ~16 min  | 500      |
| `04-spike.js`     | Sudden burst & recovery                | ~5 min   | 1000     |

## Running

```bash
# Smoke first — ALWAYS
k6 run -e BASE_URL=http://localhost:8080 perf/01-smoke.js

# Then the actual scenarios
k6 run -e BASE_URL=http://localhost:8080 perf/02-load.js
k6 run -e BASE_URL=http://localhost:8080 perf/03-stress.js
k6 run -e BASE_URL=http://localhost:8080 perf/04-spike.js
```

### Save results
```bash
k6 run --out json=perf-results.json perf/02-load.js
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
HikariCP pool will explain most "why is it slow?" mysteries.

## CI integration

In CI run the smoke test on every build, the load test nightly, and
stress/spike weekly (or on demand). Example GitHub Action snippet:

```yaml
- uses: grafana/setup-k6-action@v1
- run: k6 run --quiet perf/01-smoke.js
  env:
    BASE_URL: http://staging.internal:8080
```
