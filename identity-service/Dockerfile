# syntax=docker/dockerfile:1.7
# Build context is the repository root (see docker-compose.yml).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -q -pl identity-service -am -DskipTests package

FROM eclipse-temurin:21-jre
RUN groupadd --system velvet && useradd --system --gid velvet velvet \
    && mkdir -p /keys && chown velvet:velvet /keys && chmod 700 /keys
WORKDIR /app
COPY --from=build /src/identity-service/target/app.jar app.jar
USER velvet
EXPOSE 8081
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=10 \
  CMD curl -fs http://localhost:8081/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
