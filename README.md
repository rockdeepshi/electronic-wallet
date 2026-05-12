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

- Java 17+
- Maven 3.8+
- Docker (for MySQL)

### 1. 配置环境变量（首次启动必读）

本项目所有秘钥（数据库密码、JWT secret 等）均通过环境变量注入，**不会提交到 git**。

```bash
# 1. 复制模板
cp .env.example .env

# 2. 生成强随机的 JWT 密钥
openssl rand -base64 64

# 3. 编辑 .env，填入真实值
vim .env
```

> ⚠️ `.env` 已在 `.gitignore` 中，请勿强制提交。生产环境应使用 Vault / AWS Secrets Manager 等专业工具。

### 2. Start MySQL Database

```bash
# 从项目根目录启动，自动加载 .env
docker-compose -f docker/docker-compose.yml --env-file .env up -d
```

### 3. Build and Run

```bash
# 加载环境变量后启动
set -a && source .env && set +a
mvn clean package -DskipTests
java -jar target/electronic-wallet-1.0.0.jar
```

The application will be available at `http://localhost:8080`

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
| GET | `/api/account/transactions` | Get transaction history |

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

This project includes comprehensive code quality tools:

| Tool | Purpose | Maven Command |
|------|---------|---------------|
| **Checkstyle** | Code style checking | `mvn checkstyle:check` |
| **SpotBugs** | Static bug detection | `mvn spotbugs:check` |
| **JaCoCo** | Test coverage analysis | `mvn jacoco:report` |
| **Pitest** | Mutation testing | `mvn org.pitest:pitest-maven:mutationCoverage` |
| **Testcontainers** | Integration testing with real databases | `mvn test -Dtest=TestcontainersIntegrationTest` |
| **OWASP** | Security vulnerability scanning | `mvn org.owasp:dependency-check-maven:check` |

### Running Quality Checks

```bash
# Run all checks
mvn verify

# Run unit tests only
mvn test

# Generate coverage report
mvn test jacoco:report
open target/site/jacoco/index.html

# Run mutation testing
mvn org.pitest:pitest-maven:mutationCoverage
open target/pit-reports/index.html
```

## Testing

### Unit Tests
```bash
mvn test -Dtest=*ServiceTest
```

### Integration Tests
```bash
# Requires Docker running
mvn test -Dtest=*IntegrationTest
```

### Performance Tests
```bash
mvn test -Dtest=BenchmarkTest
```

## CI/CD

GitHub Actions workflows are configured in `.github/workflows/`:

- **ci.yml**: Main CI pipeline with build, test, and quality checks
- **security-scan.yml**: Scheduled security scanning

### Pipeline Stages

1. **Build**: Compile and package
2. **Static Analysis**: Checkstyle + SpotBugs
3. **Unit Tests**: JUnit5 + Mockito
4. **Coverage**: JaCoCo report (80%+ line coverage required)
5. **Mutation Testing**: Pitest (70%+ mutation coverage)
6. **Integration Tests**: Testcontainers with MySQL
7. **Security Scan**: OWASP Dependency Check
8. **Package**: Build Docker image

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
│   │   ├── controller/      # Integration tests
│   │   ├── integration/      # Testcontainers tests
│   │   └── benchmark/        # Performance tests
│   └── resources/
│       ├── application-test.yml
│       └── schema-h2.sql
├── docker/
│   └── docker-compose.yml    # MySQL setup
├── .github/workflows/         # CI/CD pipelines
├── checkstyle/               # Checkstyle config
├── pom.xml
└── Dockerfile
```

## Configuration

### application.yml

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/wallet_db
    username: wallet_user
    password: wallet_password

jwt:
  secret: your-secret-key
  expiration: 86400000  # 24 hours

server:
  port: 8080
```

## Contributing

1. Follow Checkstyle rules (`mvn checkstyle:check`)
2. Maintain 80%+ code coverage
3. Pass all mutation tests before merging
4. No critical security vulnerabilities

## License

MIT