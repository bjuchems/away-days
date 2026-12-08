FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
COPY modules/general-data-service/build.gradle.kts modules/general-data-service/
COPY modules/user-management-service/build.gradle.kts modules/user-management-service/
COPY modules/user-management-service/src/main modules/user-management-service/src/main
RUN --mount=type=cache,target=/root/.gradle,sharing=locked ./gradlew --no-daemon :user-management-service:bootJar

FROM azul/zulu-openjdk:25-jre
WORKDIR /app
COPY --from=build /src/modules/user-management-service/build/libs/user-management-service-1.0.jar /app/service.jar
ENTRYPOINT ["java", "-jar", "/app/service.jar"]
