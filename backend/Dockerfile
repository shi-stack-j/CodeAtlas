# CodeAtlas Backend — Multi-stage Docker build for Render Free
# Stage 1: Build the application with Maven + JDK 21
FROM maven:3.9.9-eclipse-temurin-21 AS builder

WORKDIR /build

COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline

COPY src ./src
RUN mvn -q -DskipTests package

# Stage 2: Runtime — JRE 21, tuned for Render Free 512 MB RAM
FROM eclipse-temurin:21-jre AS runner

WORKDIR /app

COPY --from=builder /build/target/codeatlas-backend-0.2.0-SNAPSHOT.jar /app/app.jar

# Conservative JVM settings for 512 MB RAM containers
ENV JAVA_OPTS="-Xmx300m -XX:MaxMetaspaceSize=128m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError"

# Listen on Render's PORT, defaulting to 8080
ENV SERVER_PORT=8080

EXPOSE 8080

COPY docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN chmod +x /usr/local/bin/docker-entrypoint.sh

ENTRYPOINT ["docker-entrypoint.sh"]
