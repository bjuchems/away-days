import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("org.springframework.boot") version "4.2.0" apply false
    id("io.freefair.lombok") version "9.2.0" apply false
}

subprojects {
    group = "org.awaydays"
    version = "1.0"

    repositories {
        mavenCentral()
    }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(25))
        }

        dependencies {
            add("implementation", platform(SpringBootPlugin.BOM_COORDINATES))
            add("implementation", platform("org.springframework.cloud:spring-cloud-openfeign-dependencies:5.1.0"))
            add("implementation", "org.springframework.boot:spring-boot-starter-actuator")
            add("implementation", "org.springframework.boot:spring-boot-starter-opentelemetry")
            add("implementation", "org.springframework.cloud:spring-cloud-starter-openfeign")
            add("implementation", "io.github.openfeign:feign-micrometer")
            add("testImplementation", "org.springframework.boot:spring-boot-starter-test")
            add("testImplementation", "org.wiremock:wiremock-standalone:3.13.2")
            add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher")
        }

        tasks.withType<Test>().configureEach {
            useJUnitPlatform()
        }
    }
}
