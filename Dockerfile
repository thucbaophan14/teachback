# Container image for the Ktor server (used by the Render deploy in render.yaml).
# Builds only :server and :core; the Android SDK is not needed for that.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
RUN ./gradlew --no-daemon -q \
    -Dorg.gradle.jvmargs=-Xmx1536m \
    -Pkotlin.compiler.execution.strategy=in-process \
    :server:installDist

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/server/build/install/server /app
ENV DATA_DIR=/app/data \
    JAVA_OPTS="-Xmx320m"
EXPOSE 8080
CMD ["/app/bin/server"]
