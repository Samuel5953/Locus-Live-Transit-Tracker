FROM eclipse-temurin:21-jdk AS build

WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY common common
COPY server server

RUN ./mvnw -B -q -DskipTests package \
    && cp server/target/smartbus-server-*.jar /workspace/app.jar

FROM eclipse-temurin:21-jre

RUN groupadd --system smartbus \
    && useradd --system --gid smartbus --home-dir /app smartbus \
    && apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /workspace/app.jar /app/app.jar

USER smartbus

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=5 \
    CMD curl -fsS http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
