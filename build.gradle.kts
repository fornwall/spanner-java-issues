plugins {
    java
    id("me.champeau.jmh") version "0.7.3"
}

// Local checkout of https://github.com/googleapis/google-cloud-java that the
// Spanner client is built from. Edit this path to point at your own checkout.
val googleCloudJavaCheckout = file("${System.getProperty("user.home")}/src/google-cloud-java")

// The version built by the checkout, e.g. "6.120.0-SNAPSHOT".
val localSpannerVersion = Regex("<artifactId>google-cloud-spanner</artifactId>\\s*<version>([^<]+)</version>")
    .find(googleCloudJavaCheckout.resolve("java-spanner/google-cloud-spanner/pom.xml").readText())!!
    .groupValues[1]

repositories {
    mavenLocal()
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    implementation("com.google.cloud:google-cloud-spanner:$localSpannerVersion")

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

// One-time setup: installs sdk-platform-java (gax, java-core, shared BOMs) that the
// Spanner client poms reference as SNAPSHOT versions.
tasks.register<Exec>("installLocalSdkPlatform") {
    description = "Builds sdk-platform-java from the local checkout and installs it into ~/.m2."
    workingDir = googleCloudJavaCheckout.resolve("sdk-platform-java")
    commandLine(
        "mvn", "-B", "-ntp", "clean", "install",
        "-DskipTests", "-Dmaven.javadoc.skip=true", "-Dcheckstyle.skip=true",
    )
}

// Run after every change to the Spanner client code in the checkout.
tasks.register<Exec>("installLocalSpannerClient") {
    description = "Builds the Spanner client from the local checkout and installs it into ~/.m2."
    workingDir = googleCloudJavaCheckout
    commandLine(
        "mvn", "-B", "-ntp", "clean", "install", "-DskipTests",
        "-pl", "java-spanner/google-cloud-spanner", "-am",
    )
}
