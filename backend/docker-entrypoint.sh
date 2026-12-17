#!/bin/sh
# Map Render's PORT to Spring Boot's SERVER_PORT (default 8080)
export SERVER_PORT="${PORT:-8080}"
exec java $JAVA_OPTS -jar /app/app.jar
