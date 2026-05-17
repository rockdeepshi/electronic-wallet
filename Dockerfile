# =============================================================
# Multi-stage build for electronic-wallet Spring Boot service.
#
# Stage 1 (builder): use a multi-arch Maven + JDK image to compile and
#   package the fat jar. Dependencies are downloaded in a separate
#   layer (BEFORE copying src/) so iterative code changes don't
#   re-download the Maven repo on every build.
#
# Stage 2 (runtime): use a multi-arch JRE image, no build tools, smaller
#   attack surface than a full JDK image.
# =============================================================

# ---------- Stage 1: build ----------
# Avoid alpine here: eclipse-temurin alpine tags do not provide all platforms
# such as linux/arm64 on Apple Silicon.
FROM maven:3.9.9-eclipse-temurin-17 AS builder

WORKDIR /app

# Cache dependencies layer: only re-runs when pom.xml changes
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Download OpenTelemetry Java agent for runtime auto-instrumentation
RUN mvn -B -q dependency:get -Dartifact=io.opentelemetry.javaagent:opentelemetry-javaagent:2.10.0 \
 && cp /root/.m2/repository/io/opentelemetry/javaagent/opentelemetry-javaagent/2.10.0/opentelemetry-javaagent-2.10.0.jar /app/opentelemetry-javaagent.jar

# Now copy source and build
COPY src ./src
RUN mvn -B -q clean package -DskipTests \
 && cp target/*.jar /app/app.jar

# ---------- Stage 2: runtime ----------
FROM eclipse-temurin:17-jre-jammy

WORKDIR /app

# wget is used by docker-compose healthcheck against /actuator/health.
RUN apt-get update \
 && apt-get install -y --no-install-recommends wget \
 && rm -rf /var/lib/apt/lists/*

# Run as non-root user for defense-in-depth
RUN groupadd --system app && useradd --system --gid app --home-dir /app app
USER app

COPY --from=builder /app/app.jar app.jar
COPY --from=builder /app/opentelemetry-javaagent.jar opentelemetry-javaagent.jar

EXPOSE 8080

# Container-friendly JVM flags: respect cgroup limits, exit on OOM.
# OpenTelemetry Java Agent auto-instruments Spring MVC, JDBC/MySQL, Lettuce Redis,
# Kafka clients, Logback MDC, and other supported libraries.
ENTRYPOINT ["java", \
            "-javaagent:/app/opentelemetry-javaagent.jar", \
            "-XX:+ExitOnOutOfMemoryError", \
            "-XX:MaxRAMPercentage=75.0", \
            "-Djava.security.egd=file:/dev/./urandom", \
            "-jar", "app.jar"]
