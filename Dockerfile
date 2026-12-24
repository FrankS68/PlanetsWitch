# Multi-arch (amd64 + arm64, e.g. Raspberry Pi): all base images are official multi-arch images.
# Used by docker-compose.yml; build alone with:
#   docker build --secret id=github_token,src=.github_token -t planetswitch .
# The GitHub token (classic, scope read:packages) is needed for witch-parent and witch-auth from
# GitHub Packages. As a BuildKit secret it ends up neither in the image nor in the build cache.

# pinned: the build on the Pi must not depend on Docker Hub serving a newer JDK image
FROM eclipse-temurin:21-jdk@sha256:0a3f329821dcadf54b2a3033a15e2e9f007069a9db43d7f51897e6b80e726b07 AS build
WORKDIR /build
COPY . .
RUN --mount=type=cache,target=/root/.m2 \
    --mount=type=cache,target=/root/.vaadin \
    --mount=type=secret,id=github_token,required=true \
    printf '<settings><servers><server><id>github</id><username>token</username><password>%s</password></server></servers></settings>' \
        "$(tr -d '\r\n' < /run/secrets/github_token)" > /tmp/settings.xml \
    && sh ./mvnw -s /tmp/settings.xml -B clean package -DskipTests \
    && rm /tmp/settings.xml

FROM eclipse-temurin:21-jre
# python3 runs tools/*.py (player analysis from the graph context menu); they only use the stdlib
RUN apt-get update \
    && apt-get install -y --no-install-recommends python3 \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
COPY tools/*.py tools/
# data/ (archives, analyses) and planets-credentials.properties are mounted by docker-compose.yml
VOLUME /app/data
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar", "--spring.profiles.active=prod"]
