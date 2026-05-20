# Electronic Wallet Backend

A Spring Boot backend application for electronic wallet with user authentication and transfer capabilities. This project serves as a comprehensive example of code quality assurance practices including static analysis, unit testing, mutation testing, integration testing, performance testing, and security scanning.

## Features

- **User Authentication**: Registration and login with JWT tokens
- **Account Management**: Balance查询 and transaction history
- **Transfer Service**: Account-to-account transfers with transaction history

## Tech Stack

- **Language**: Java 17
- **Framework**: Spring Boot 3.2.x
- **Database**: MySQL 8.0 + MyBatis-Plus
- **Security**: Spring Security + JWT
- **Build Tool**: Maven

## Quick Start

### Prerequisites

- Docker / Docker Desktop（**唯一硬性依赖**，本地不再要求安装 Java/Maven/MySQL）
- 可选：Java 17 + Maven 3.8+（如果你想"裸跑" `mvn spring-boot:run` 调试）

### 1. 配置环境变量（首次启动必读）

本项目所有秘钥（数据库密码、JWT secret 等）均通过环境变量注入，**不会提交到 git**。

```bash
# 1. 复制模板
cp .env.example .env

# 2. 生成强随机的 JWT 密钥（替换 .env 里 JWT_SECRET 的占位值）
openssl rand -base64 64

# 3. 编辑 .env，填入真实值
vim .env
```

> ⚠️ `.env` 已在 `.gitignore` 中，请勿强制提交。生产环境应使用 Vault / AWS Secrets Manager 等专业工具。

### 2. 一键启动（推荐）

```bash
# 在项目根目录
docker-compose -f docker/docker-compose.yml --env-file .env up -d --build
```

这条命令做的事：

1. 构建 wallet-app 镜像（多阶段：JDK 17 编译 → JRE 17 运行，非 root 用户）
2. 启动 MySQL 8.0，初始化 `${MYSQL_DATABASE}`、业务账号、数据卷
3. 启动 Kafka / Redis / Debezium Connect / observability 组件
4. 自动创建 CDC 所需 Kafka topic，并创建 Debezium MySQL 复制账号
5. 启动 app，应用启动时由 Flyway 执行 `db/migration` 下的版本化迁移，创建 `outbox_event` 等表
6. app 健康后自动向 Debezium Connect 注册 `wallet.outbox.transfer` connector，开始监听 `outbox_event` binlog 并投递 Kafka
7. app 在 `http://localhost:8080` 暴露，并自带 `/actuator/health` 健康检查

```bash
# 查看应用日志
docker-compose -f docker/docker-compose.yml logs -f app

# 停止
docker-compose -f docker/docker-compose.yml down

# 完全清理（含数据卷，慎用）
docker-compose -f docker/docker-compose.yml down -v
```

### 3. 备选：本地裸跑（仅调试用）

仅当你需要在 IDE 里 debug 应用代码时才推荐：

```bash
# 只启动 mysql 容器
docker-compose -f docker/docker-compose.yml --env-file .env up -d mysql

# 加载环境变量后启动
set -a && source .env && set +a
mvn spring-boot:run
```

## 🔐 秘钥与配置管理

| 场景 | 方案 |
|---|---|
| 本地开发 | `.env` 文件（已 gitignore）+ `.env.example` 模板 |
| CI/CD | GitHub Actions Secrets（仓库 Settings → Secrets and variables） |
| 生产环境推荐 | HashiCorp Vault / AWS Secrets Manager / 阿里云 KMS |
| 防误提交 | CI 中集成 Gitleaks + TruffleHog 双重扫描 |

**安全检查清单**：
- [x] `.gitignore` 包含 `.env`、`*.key`、`application-prod.yml` 等敏感文件
- [x] `application.yml` 中所有秘钥使用 `${ENV_VAR}` 占位符
- [x] CI 中启用 Gitleaks 扫描整个 git 历史
- [x] OWASP Dependency-Check 扫描第三方依赖漏洞
- [ ] （可选）本地配置 pre-commit hook 防止误提交

## API Endpoints

### Authentication

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/auth/register` | Register new user |
| POST | `/api/auth/login` | Login and get JWT token |

### Account

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/account/balance` | Get account balance (auth required) |
| GET | `/api/account/transactions?cursor={lastId}&size={1..100}` | Cursor-paginated transaction history. Omit `cursor` for the first page; use `nextCursor` from the previous response for subsequent pages. `size` defaults to 20, max 100. |

### Transfer

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/transfer` | Transfer funds between accounts |

### Example Requests

**Register:**
```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"username": "user1", "password": "password123"}'
```

**Login:**
```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username": "user1", "password": "password123"}'
```

**Transfer:**
```bash
curl -X POST http://localhost:8080/api/transfer \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <your-jwt-token>" \
  -d '{"fromAccountId": 1, "toAccountId": 2, "amount": 100.00}'
```

## Code Quality Tools

This project includes these Maven-configured quality and security tools:

| Tool | Purpose | Command / Trigger |
|------|---------|-------------------|
| **Checkstyle** | Code style gate; warning-level violations fail the build | `mvn checkstyle:check`; also bound to `verify` |
| **JaCoCo** | Test coverage report and coverage gate (`80%` line / `70%` branch) | `mvn test jacoco:report`; gate runs in `mvn verify` |
| **Pitest** | Mutation testing for service-layer unit tests | `mvn org.pitest:pitest-maven:mutationCoverage` |
| **OWASP Dependency-Check** | SCA dependency CVE scan; fails on CVSS `>= 7` | `mvn org.owasp:dependency-check-maven:check`; or `mvn verify -Psecurity-scan` |
| **SonarQube Scanner** | Optional SAST + code quality + coverage dashboard | `mvn clean verify sonar:sonar -Dsonar.host.url=... -Dsonar.token=...` |

Not Maven-plugin based, but also part of the project quality gates:

| Tool | Purpose | Command / Trigger |
|------|---------|-------------------|
| **Testcontainers** | Real MySQL integration/E2E testing | `mvn test -Dtest='com.wallet.integration.**,com.wallet.e2e.**'` |
| **CodeQL** | GitHub SAST code scanning | `.github/workflows/security-scan.yml` |
| **Gitleaks / TruffleHog** | Secret leak scanning | `.github/workflows/security-scan.yml` |
| **Trivy** | Container image vulnerability scanning | `.github/workflows/security-scan.yml` |

### Running Quality Checks

```bash
# Run Maven verify gates: Checkstyle + tests + JaCoCo gate
mvn verify

# Run fast unit/controller tests only, excluding Docker-backed tests
mvn test -Dtest='!com.wallet.integration.**,!com.wallet.e2e.**'

# Run real MySQL integration and E2E tests
mvn test -Dtest='com.wallet.integration.**,com.wallet.e2e.**'

# Generate coverage report
mvn test jacoco:report
open target/site/jacoco/index.html

# Run OWASP dependency scan as a release/security gate
mvn verify -Psecurity-scan

# Run mutation testing
mvn org.pitest:pitest-maven:mutationCoverage
open target/pit-reports/index.html
```

## Testing

本项目按"测试金字塔"分三层，每层用不同的工具栈：

| 层级 | 工具 | 是否需要 Docker | 用途 |
|---|---|---|---|
| 单元测试 | JUnit5 + Mockito | ❌ | 业务分支/边界条件，秒级反馈 |
| 集成测试 | **Testcontainers**（真 MySQL 8.0 / Redis）+ Embedded Kafka | ✅ | Flyway / 事务 / 并发转账 / 安全链路 / SQL 分页 / Redis 缓存 / Kafka 消费者 |
| E2E 测试 | SpringBootTest RANDOM_PORT + TestRestTemplate + Testcontainers | ✅ | 从真实 HTTP 入口验证注册、登录、转账、余额、流水、outbox 落库 |
| CDC 冒烟 | Docker Compose + Debezium + Kafka | ✅（compose 起全套） | 验证 `outbox_event` 经 Debezium CDC 投递到 Kafka topic |
| 性能测试 | k6 | ✅（compose 起全套） | 接口压测，见 `perf/` |

### 查看测试报告

| 测试类型 | 执行命令 | 查看报告 |
|---|---|---|
| 单元测试 | `mvn test -Dtest='!com.wallet.integration.**,!com.wallet.e2e.**'` | 原始结果：`target/surefire-reports/`；HTML：`mvn surefire-report:report-only && open target/reports/surefire.html` |
| 集成测试 | `mvn test -Dtest='com.wallet.integration.**'` | 同上，报告中会显示 `com.wallet.integration.*` 每个用例的通过/失败/跳过和耗时 |
| E2E 测试 | `mvn test -Dtest='com.wallet.e2e.**'` | 同上，报告中会显示 `com.wallet.e2e.*` 每个 HTTP 流程用例结果 |
| Allure 测试报告 | `mvn verify -Ptest-report` | `open target/allure-report/index.html`；报告展示 `@DisplayName`、`@Tag`、Allure `Feature/Story`、通过/失败和耗时 |
| 覆盖率 | `mvn test jacoco:report` 或 `mvn verify` | `open target/site/jacoco/index.html` |
| 变异测试 | `mvn org.pitest:pitest-maven:mutationCoverage` | `open target/pit-reports/index.html` |
| CDC 冒烟 | `mvn verify -Pcdc-smoke -DskipTests -Djacoco.skip=true` | Maven 会启动 compose CDC 脚本；终端输出会显示插入的 `event_id` 是否到达 Kafka topic |
| 性能测试 | `bash scripts/seed-perf-data.sh && set -a && source target/perf.env && set +a && k6 run perf/01-smoke.js` | 终端摘要；如需保存：`k6 run --summary-export target/k6-summary.json perf/01-smoke.js` |

> `maven-surefire-plugin` 负责执行 JUnit 测试并生成 `target/surefire-reports/*.xml/*.txt`；`maven-surefire-report-plugin` 的 `report-only` 目标会把已有测试结果渲染成 `target/reports/surefire.html`。如果连续跑不同测试子集，报告通常反映最近一次测试输出，必要时先 `mvn clean`。
>
> Allure 已集成到 Maven：执行 `mvn test` 会写入 `target/allure-results`；执行 `mvn verify -Ptest-report` 会在 `target/allure-report` 生成可读报告。`test-report` profile 聚焦测试报告生成，会跳过 JaCoCo/Checkstyle 门禁；质量门禁仍使用常规 `mvn verify`。核心测试使用 JUnit `@DisplayName`/`@Tag` 和 Allure `@Feature`/`@Story` 标注用例作用、模块和层级。

### 1. 单元测试

```bash
# 排除集成测试和 E2E 测试包
mvn test -Dtest='!com.wallet.integration.**,!com.wallet.e2e.**'

# 生成并打开用例通过/失败 HTML 报告
mvn surefire-report:report-only
open target/reports/surefire.html
```

### 2. 集成测试（真 MySQL）

```bash
# 需要本地 Docker 运行，会自动拉起 mysql:8.0.36 容器
mvn test -Dtest='com.wallet.integration.**'

# 生成并打开集成测试报告
mvn surefire-report:report-only
open target/reports/surefire.html
```

> 写新集成测试时，优先继承 `AbstractWalletIntegrationTest` 获取清表和造数工具；如只需要容器基础设施，可继承 `AbstractMySqlIntegrationTest`。整个 JVM 共享一个 MySQL 容器（singleton 模式，CI 上明显加速）。

### 3. E2E 测试

```bash
# 跑端到端 HTTP 冒烟测试
mvn test -Dtest='com.wallet.e2e.**'

# 生成并打开 E2E 测试报告
mvn surefire-report:report-only
open target/reports/surefire.html
```

### 4. Allure 测试报告

```bash
# 运行测试并生成 Allure HTML 报告
mvn verify -Ptest-report
open target/allure-report/index.html

# 只跑某一类 tag，例如 redis / kafka / security / integration / e2e
mvn test -Dgroups=redis

# 临时打开 Allure 本地报告服务
mvn allure:serve
```

### 5. 覆盖率报告

```bash
# 生成 JaCoCo 覆盖率报告；mvn verify 也会生成并执行覆盖率门禁
mvn test jacoco:report
open target/site/jacoco/index.html
```

### 6. CDC 冒烟测试（Debezium → Kafka）

```bash
# 需要 .env 存在；Maven 会通过 cdc-smoke profile 启动 compose CDC 冒烟脚本，
# 插入一条 outbox_event，然后从 wallet.outbox.transfer topic 验证 Debezium 是否已投递消息。
mvn verify -Pcdc-smoke -DskipTests -Djacoco.skip=true
```

如需只调试脚本本身，也可以直接运行：`bash scripts/smoke-cdc-outbox.sh`。

### 7. 性能测试

```bash
# 起整套服务
docker-compose -f docker/docker-compose.yml --env-file .env up -d --build

# 准备幂等的压测用户、账户、余额，并写入 target/perf.env
bash scripts/seed-perf-data.sh
set -a && source target/perf.env && set +a

# 跑 k6，并保存 JSON 摘要
k6 run --summary-export target/k6-summary.json perf/01-smoke.js
```

## CI/CD

GitHub Actions 工作流位于 `.github/workflows/`：

- **`ci.yml`** — PR / push 触发的主流水线
- **`release.yml`** — 手动触发的 CD/release 流水线：验证候选版本、推送镜像、执行目标环境 Flyway migration、可选部署
- **`security-scan.yml`** — Gitleaks / TruffleHog / OWASP / Trivy，独立按周触发

### `ci.yml` 流水线分层

```
lint  ─┬─►  unit-test       ─┐
       └─►  integration-test ─┴─► docker-build  (PR 也跑，主干才 push)

(workflow_dispatch 手动触发) ─► mutation-test   (Pitest，太重不卡 PR)
```

### `release.yml` 发布流程

`release.yml` 只支持手动触发，推荐通过 GitHub Environments 给 `staging` / `production` 配置审批和环境级 Secrets。生产发布只能从 `main` 分支触发。

```
workflow_dispatch
  ↓
verify-release-candidate   # 重新跑 verify，Flyway 只作用于 Testcontainers 临时 MySQL
  ↓
build-and-push-image       # 推送 ghcr.io/<owner>/<repo>/wallet-app:<tag>
  ↓
migrate-database           # 对目标环境数据库执行 Flyway migrate
  ↓
deploy                     # 可选：调用 DEPLOY_WEBHOOK_URL
```

目标环境需要配置这些 Secrets：

| Secret | 说明 |
|---|---|
| `DB_MIGRATION_URL` | 目标环境数据库 JDBC URL |
| `DB_MIGRATION_USER` | 专用 migration 账号，允许 `CREATE` / `ALTER` / `INDEX` 等 DDL |
| `DB_MIGRATION_PASSWORD` | migration 账号密码 |
| `DEPLOY_WEBHOOK_URL` | 可选，镜像推送和迁移成功后调用的部署 webhook |

### 关键设计权衡

| 问题 | 决策 | 理由 |
|---|---|---|
| 集成测试用 GitHub `services: mysql` 还是 Testcontainers？ | **Testcontainers** | 本地 = CI 行为一致；并行测试容器隔离 |
| Pitest 是否每次 PR 跑？ | 否，改 `workflow_dispatch` | 单次 10min+，PR 等不起 |
| Docker 镜像何时推 registry？ | 仅 main 分支 push 时 | PR 仅验证 build 不腐烂 |
| 覆盖率门禁加在哪？ | JaCoCo 绑 `verify` 阶段 | 本地 `mvn verify` 与 CI 行为完全一致，不靠 CI 脚本约定 |
| 生产数据库 migration 放在哪？ | `release.yml` 的环境审批后执行 | PR CI 只迁移一次性数据库；长期环境只在 release 流程迁移 |

### 业界最佳实践对照

| 实践 | 本项目 | 备注 |
|---|---|---|
| 一键本地起整套（compose） | ✅ | `docker-compose up` |
| Dockerfile 多阶段 + 非 root | ✅ | multi-arch Maven/JDK builder + Temurin JRE + USER app |
| 集成测试用 Testcontainers | ✅ | `AbstractMySqlIntegrationTest` |
| 镜像漏洞扫描（Trivy） | ✅ | `security-scan.yml` |
| 秘钥扫描（Gitleaks/TruffleHog） | ✅ | 双工具互补 |
| SCA（OWASP Dep-Check） | ✅ | CVSS≥7 fail build |
| 数据库迁移工具（Flyway/Liquibase） | ✅ | 使用 Flyway 版本化迁移，主配置禁用 `schema.sql` 自动初始化 |
| Helm/K8s manifest | ❌ TODO | 当前只有 compose，到生产前需补 |

## Project Structure

```
electronic-wallet/
├── src/main/java/com/wallet/
│   ├── WalletApplication.java
│   ├── config/              # Configuration classes
│   ├── controller/          # REST controllers
│   ├── service/             # Business logic
│   ├── repository/          # Data access (MyBatis)
│   ├── model/               # Entity classes
│   ├── dto/                 # Data transfer objects
│   ├── security/            # JWT authentication
│   └── exception/           # Exception handling
├── src/test/
│   ├── java/com/wallet/
│   │   ├── service/         # Unit tests
│   │   ├── controller/      # Controller tests
│   │   ├── integration/     # Testcontainers integration tests
│   │   └── e2e/             # HTTP end-to-end smoke tests
│   └── resources/
│       ├── application-test.yml          # H2 profile (legacy)
│       ├── application-testcontainers.yml # Real MySQL profile
│       └── schema-h2.sql
├── src/main/resources/db/migration/       # Flyway migrations
├── docker/
│   └── docker-compose.yml    # app + mysql 一键起
├── .github/workflows/
│   ├── ci.yml                # 主 CI（lint→unit→it→docker）
│   ├── release.yml           # 手动 CD/release（verify→image→migration→deploy）
│   └── security-scan.yml     # 秘钥/SCA/SAST/容器扫描
├── checkstyle/
├── perf/                     # k6 性能测试脚本
├── scripts/                  # 本地工具脚本，如压测数据 seed
├── .env.example              # 环境变量模板
├── pom.xml
└── Dockerfile                # 多阶段构建，非 root
```

## Configuration

所有配置走环境变量，详见 `.env.example`。`application.yml` 中所有秘钥使用 `${ENV_VAR}` 占位，启动时由

- `docker-compose --env-file .env`（推荐）
- 或 `set -a && source .env && set +a`（裸跑）

注入。**生产环境严禁把真实值写进任何 `.yml` 文件**，应通过 K8s Secret / Vault 注入。

## Contributing

1. Follow Checkstyle rules (`mvn checkstyle:check`)
2. Maintain 80%+ code coverage
3. Pass all mutation tests before merging
4. No critical security vulnerabilities

## License

MIT