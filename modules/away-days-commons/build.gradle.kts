plugins {
    `java-library`
    id("io.freefair.lombok")
}

dependencies {
    api(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    api("jakarta.validation:jakarta.validation-api")
    compileOnly("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("com.fasterxml.jackson.core:jackson-annotations")
}
