import org.gradle.jvm.tasks.Jar
import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    id("org.springframework.boot") version "4.2.0" apply false
    id("io.freefair.lombok") version "9.2.0" apply false
}

val productVersion = providers.fileContents(layout.projectDirectory.file("VERSION")).asText.get().trim()
val buildVersion = providers.environmentVariable("AWAY_DAYS_BUILD_VERSION").orElse(
    providers.exec {
        val python = if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
        commandLine(python, rootProject.file("bin/ops/version.py"))
    }.standardOutput.asText.map { it.trim() }
)

allprojects {
    version = productVersion
}

subprojects {
    group = "org.awaydays"
    tasks.withType<Jar>().configureEach {
        manifest.attributes("Implementation-Version" to buildVersion.get())
    }

    repositories {
        mavenCentral()
    }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            toolchain.languageVersion.set(JavaLanguageVersion.of(25))
        }
    }

    plugins.withType<SpringBootPlugin> {
        dependencies {
            add("implementation", project(":away-days-commons"))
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
