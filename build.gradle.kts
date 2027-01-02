plugins {
    java
    `maven-publish`
}

group = "com.fahmatrix" // Replace with your group
version = "0.2.0"

// ./gradlew sonar
if (gradle.startParameter.taskNames.any { it.removePrefix(":") in listOf("sonar", "sonarqube") }) {
    apply(from = "gradle/sonar.gradle")
}

java {
    withSourcesJar()  // ← Recommended
    withJavadocJar()  // ← Recommended
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            
            groupId = "com.fahmatrix"
            artifactId = "fahmatrix" // replace with your actual artifact name
        }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Test-only: the published library must stay free of runtime dependencies.
    // After changing a version, update the expected checksums with
    // ./gradlew --write-verification-metadata sha256 build
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Build with any JDK 17+, always targeting the Java 17 API and bytecode.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
}

tasks.javadoc {
    exclude("com/fahmatrix/Importers/**")
    exclude("com/fahmatrix/Exporters/**")
    exclude("com/fahmatrix/Helpers/**")
    exclude("examples/**")
}