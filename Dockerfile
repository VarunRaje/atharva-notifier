# Packages a jar built beforehand: no source code goes into the image.
# Build the jar first:  ./gradlew bootJar   (creates build/libs/atharva-notifier.jar)
FROM eclipse-temurin:25-jre
WORKDIR /app

RUN groupadd --system app && useradd --system --gid app app
COPY build/libs/atharva-notifier.jar /app/app.jar

# Settings come from environment variables (LISTMONK_URL, LISTMONK_TOKEN, ...).
# A conf/application.yml mounted at /app/conf/ is also read, if present.
ENV SPRING_CONFIG_ADDITIONAL_LOCATION=optional:file:/app/conf/ \
    TZ=Asia/Kolkata \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"

USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
