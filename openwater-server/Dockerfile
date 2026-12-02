# syntax=docker/dockerfile:1.7
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY . .
RUN --mount=type=cache,id=openwater-maven,target=/root/.m2 mvn -B -pl server -am package -DskipTests

FROM eclipse-temurin:17-jre-alpine
RUN addgroup -S openwater && adduser -S -G openwater openwater
WORKDIR /app
COPY --from=build --chown=openwater:openwater /build/server/target/openwater-server-*.jar /app/openwater.jar
USER openwater
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/openwater.jar"]
