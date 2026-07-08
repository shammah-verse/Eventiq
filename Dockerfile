# --- Build stage ---
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
# Cache dependencies separately from source so code-only changes don't
# re-download the internet on every rebuild.
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B clean package -DskipTests

# --- Run stage ---
FROM eclipse-temurin:21-jre-alpine AS run
WORKDIR /app

# Run as a non-root user rather than the container default root.
RUN addgroup -S eventiq && adduser -S eventiq -G eventiq
COPY --from=build /build/target/backend-*.jar /app/app.jar
RUN chown eventiq:eventiq /app/app.jar
USER eventiq

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
