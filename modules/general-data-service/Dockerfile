FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY modules/general-data-service/build.gradle.kts modules/general-data-service/
COPY modules/user-management-service/build.gradle.kts modules/user-management-service/
COPY modules/general-data-service/src modules/general-data-service/src
RUN --mount=type=cache,target=/root/.gradle,sharing=locked ./gradlew --no-daemon :general-data-service:build

FROM azul/zulu-openjdk:25-jre
WORKDIR /app
COPY --from=build /src/modules/general-data-service/build/libs/general-data-service-1.0.jar /app/service.jar
ENTRYPOINT ["java", "-jar", "/app/service.jar"]
