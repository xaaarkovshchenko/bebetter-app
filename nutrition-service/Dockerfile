# Image des Ernährungsdienstes für das Hosting (docker compose -f deploy/docker-compose.prod.yml).
# Stufe 1 baut das JAR mit Maven, Stufe 2 enthält nur die Java-Laufzeit und das JAR.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
# Nicht als root laufen
RUN useradd --system --uid 10001 bebetter
COPY --from=build /app/target/nutrition-service-0.0.1-SNAPSHOT.jar app.jar
COPY entrypoint.sh /app/entrypoint.sh
RUN chmod 755 /app/entrypoint.sh
USER bebetter
EXPOSE 8081
ENTRYPOINT ["/app/entrypoint.sh"]
