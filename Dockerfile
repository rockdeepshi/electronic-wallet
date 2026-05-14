# =============================================================
# Multi-stage build for electronic-wallet Spring Boot service.
#
# Stage 1 (builder): use a JDK image with Maven to compile and
#   package the fat jar. Dependencies are downloaded in a separate
#   layer (BEFORE copying src/) so iterative code changes don't
#   re-download the Maven repo on every build.
#
# Stage 2 (runtime): minimal JRE image, no build tools, smaller
#   attack surface and image size.
# =============================================================

# ---------- Stage 1: build ----------
FROM eclipse-temurin:17-jdk-alpine AS builder

WORKDIR /app

# Maven is needed only at build time
RUN apk add --no-cache maven

# Cache dependencies layer: only re-runs when pom.xml changes
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Now copy source and build
COPY src ./src
RUN mvn -B -q clean package -DskipTests \
 && cp target/*.jar /app/app.jar

# ---------- Stage 2: runtime ----------
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# wget is used by docker-compose healthcheck against /actuator/health.
# Alpine's busybox wget is enough; install only if missing.
RUN apk add --no-cache wget

# Run as non-root user for defense-in-depth
RUN addgroup -S app && adduser -S -G app app
USER app

COPY --from=builder /app/app.jar app.jar

EXPOSE 8080

# Container-friendly JVM flags: respect cgroup limits, exit on OOM.
ENTRYPOINT ["java", \
            "-XX:+ExitOnOutOfMemoryError", \
            "-XX:MaxRAMPercentage=75.0", \
            "-Djava.security.egd=file:/dev/./urandom", \
            "-jar", "app.jar"]
