FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts VERSION ./
COPY gradle gradle
COPY modules/away-days-commons/build.gradle.kts modules/away-days-commons/
COPY modules/away-days-commons/src modules/away-days-commons/src
COPY modules/general-data-service/build.gradle.kts modules/general-data-service/
COPY modules/user-management-service/build.gradle.kts modules/user-management-service/
COPY modules/user-management-service/src/main modules/user-management-service/src/main
ARG AWAY_DAYS_BUILD_VERSION
RUN --mount=type=cache,target=/root/.gradle,sharing=locked \
    AWAY_DAYS_BUILD_VERSION="${AWAY_DAYS_BUILD_VERSION:-$(cat VERSION)-dev}" ./gradlew --no-daemon :user-management-service:bootJar && \
    cp "modules/user-management-service/build/libs/user-management-service-$(cat VERSION).jar" /tmp/service.jar

FROM azul/zulu-openjdk:25-jre
WORKDIR /app
COPY --from=build /tmp/service.jar /app/service.jar
ENTRYPOINT ["java", "-jar", "/app/service.jar"]
