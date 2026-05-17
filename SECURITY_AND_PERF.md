# Security Scanning & Performance Testing

A consolidated guide for the wallet backend's quality gates.

| Concern              | Tool                       | Type  | Trigger                |
|----------------------|----------------------------|-------|------------------------|
| Dependency CVEs      | OWASP Dependency-Check     | SCA   | `mvn verify -Psecurity-scan` / `security-scan.yml` |
| Code SAST            | CodeQL                     | SAST  | `security-scan.yml`    |
| Code SAST + Quality  | SonarQube                  | SAST  | `mvn sonar:sonar`      |
| Runtime API attacks  | OWASP ZAP                  | DAST  | Docker, against staging |
| Leaked secrets       | gitleaks                   | —     | pre-commit hook + CI   |
| API performance      | k6                         | Perf  | `k6 run perf/*.js`     |
| Server-side metrics  | Spring Actuator + Prometheus | Obs | `/actuator/prometheus` |

---

## 1. Dependency vulnerability scanning (SCA) — OWASP Dependency-Check

Detects known CVEs in third-party JARs. Catches things like Log4Shell,
Spring4Shell, etc.

```bash
# Ad-hoc scan (does NOT fail the build)
mvn dependency-check:check

# Full security gate (fails build if any CVSS >= 7)
mvn verify -Psecurity-scan
```

- Report: `target/dependency-check-report.html`
- First run downloads the NVD database (~500 MB), subsequent runs are
  incremental.
- Suppress accepted false-positives in `owasp-suppressions.xml` (template
  comments included). **Always include a justification.**

---

## 2. Code static analysis (SAST)

CI uses **CodeQL** as the default SAST gate. It scans Java source code for
vulnerable patterns and uploads findings to GitHub Code Scanning.

SonarQube remains optional for teams that want a persistent dashboard for SAST,
code smells, complexity, and JaCoCo coverage aggregation.

### CI SAST via CodeQL

CodeQL runs in `.github/workflows/security-scan.yml` with:

```yaml
queries: security-extended,security-and-quality
```

### Optional local SonarQube via Docker
```bash
docker run -d --name sonarqube -p 9000:9000 sonarqube:lts-community
# UI:  http://localhost:9000   (admin / admin on first login)
```

Generate a token in the Sonar UI, then:
```bash
mvn clean verify sonar:sonar \
    -Dsonar.host.url=http://localhost:9000 \
    -Dsonar.token=<YOUR_TOKEN>
```

> Note: Sonar **Community** Edition does NOT include SCA — that's why we
> still run OWASP Dependency-Check separately.

---

## 3. Dynamic API security scan (DAST) — OWASP ZAP

Black-box scan: sends real attack payloads to running endpoints.
**Never run against production.** Run against staging or a local instance.

```bash
# 1. Start the backend locally
mvn spring-boot:run

# 2. Run ZAP against the OpenAPI spec
mkdir -p security-reports
docker run --rm \
    -v "$(pwd)/security-reports:/zap/wrk:rw" \
    ghcr.io/zaproxy/zaproxy:stable \
    zap-api-scan.py \
        -t http://host.docker.internal:8080/v3/api-docs \
        -f openapi \
        -r zap-report.html
```

> Requires `springdoc-openapi-starter-webmvc-ui` to expose `/v3/api-docs`.
> If you don't want OpenAPI, fall back to `zap-baseline.py -t <url>` for
> a passive scan.

---

## 4. Secret scanning — gitleaks

Three lines of defence against committing secrets to git:

### a) Pre-commit hook (developer machine)
```bash
brew install gitleaks
git config core.hooksPath .githooks   # one-time, per clone
```
Now every `git commit` runs `gitleaks protect --staged` and blocks on hits.
Bypass only with `git commit --no-verify` (audited in code review).

### b) CI-side scan (catches `--no-verify` bypasses)
```bash
gitleaks detect --source . --config .gitleaks.toml --verbose
```

### c) Periodic full-history scan
```bash
gitleaks detect --source . --config .gitleaks.toml --log-opts="--all"
```

**If a real secret is ever committed:**
1. **Revoke it immediately** at the source (cloud console / KMS).
   *Removing the line is NOT enough — git history still has it.*
2. Use `git filter-repo` to purge from history.
3. Force-push (coordinate with the team).

---

## 5. Performance testing — k6

See [`perf/README.md`](./perf/README.md) for the full guide.

```bash
brew install k6
docker-compose -f docker/docker-compose.yml --env-file .env up -d --build

# Prepare deterministic perf users, balances, and account ids
bash scripts/seed-perf-data.sh
set -a && source target/perf.env && set +a

# Always start with the smoke test
k6 run perf/01-smoke.js

# Then the real scenarios
k6 run perf/02-load.js     # 50 VUs × 5 min — SLO baseline
k6 run perf/03-stress.js   # ramp to 500 VUs — find the knee
k6 run perf/04-spike.js    # 0 → 1000 VU spike — recovery test
```

### Server-side observability

While k6 measures from the client, scrape Prometheus from the server to see
JVM, GC, and HikariCP metrics:

```
http://localhost:8080/actuator/prometheus
```

Endpoints exposed (via `management.endpoints.web.exposure.include`):
`health`, `info`, `metrics`, `prometheus`.

> **Prod hardening reminder**: never expose `/actuator/*` to the public
> internet. Restrict via reverse-proxy ACL or a separate management port.

---

## Recommended CI pipeline

```
1. mvn checkstyle:check                    # style
2. mvn test                                # unit tests + jacoco
3. gitleaks detect --source .              # secret scan
4. mvn verify -Psecurity-scan              # checkstyle + jacoco + OWASP SCA
5. mvn sonar:sonar                         # SAST + quality (publish to Sonar)
6. mvn package                             # build artifact
   --- deploy to staging ---
7. k6 run perf/01-smoke.js                 # smoke (always)
8. zap-api-scan.py ...                     # nightly only
9. k6 run perf/02-load.js                  # nightly only
```
