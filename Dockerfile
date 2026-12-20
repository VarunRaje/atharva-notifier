# Packages a jar built beforehand: no source code goes into the image.
# Build the jar first:  ./gradlew bootJar   (creates atharva-notifier-service/build/libs/atharva-notifier.jar)
FROM eclipse-temurin:25-jre
WORKDIR /app

# curl is only for the HEALTHCHECK below
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system app && useradd --system --gid app app
COPY atharva-notifier-service/build/libs/atharva-notifier.jar /app/app.jar

# Settings come from environment variables (LISTMONK_URL, LISTMONK_TOKEN, ...).
# A config/application.yml mounted at /app/config/ is also read, if present
# (Spring Boot reads ./config/ from the working folder, /app, by itself).
ENV SERVER_PORT=9001 \
    TZ=Asia/Kolkata \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

USER app
EXPOSE 9001

# Docker (and Dokploy) mark the container unhealthy if the app stops responding.
# Uses liveness, not /actuator/health, so a listmonk outage doesn't flag the app itself.
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD scheme=http; [ "$SSL_ENABLED" = "true" ] && scheme=https; \
        curl -fsk "$scheme://localhost:${SERVER_PORT}/actuator/health/liveness" > /dev/null || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
