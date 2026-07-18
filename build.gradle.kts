plugins {
    java
    id("me.champeau.jmh") version "0.7.3"
}

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    implementation(platform("com.google.cloud:libraries-bom:26.85.1"))
    implementation("com.google.cloud:google-cloud-spanner")

    testImplementation(platform("org.junit:junit-bom:6.1.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter:2.0.5")
    testImplementation("org.testcontainers:testcontainers-gcloud:2.0.5")

    jmhImplementation("org.testcontainers:testcontainers-gcloud:2.0.5")
}

tasks.test {
    useJUnitPlatform()
}
