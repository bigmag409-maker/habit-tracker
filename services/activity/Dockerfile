# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
COPY services ./services
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -pl services/activity -am package

FROM eclipse-temurin:21-jre AS runtime
WORKDIR /app
COPY --from=builder /app/services/activity/target/app.jar ./app.jar
EXPOSE 8083
USER 10001
ENTRYPOINT ["java", "-jar", "app.jar"]
