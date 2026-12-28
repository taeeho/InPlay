dependencies {
    implementation(project(":modules:core"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("com.microsoft.onnxruntime:onnxruntime:1.19.2")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("com.fasterxml.jackson.core:jackson-databind")
}

tasks.withType<Test>().configureEach {
    testLogging.showStandardStreams = true
}
