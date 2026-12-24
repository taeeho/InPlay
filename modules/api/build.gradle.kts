plugins {
    id("org.springframework.boot")
}

dependencies {
    implementation(project(":modules:core"))
    implementation(project(":modules:collector"))
    implementation(project(":modules:ingest"))
    implementation(project(":modules:ml-inference"))
    implementation(project(":modules:decision"))
    implementation(project(":modules:notify"))
    implementation(project(":modules:journal"))

    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // 경로에 버전이 들어간다. 올릴 때 templates 의 /webjars/ 링크도 함께 바꾼다 (DashboardControllerTest 가 확인).
    runtimeOnly("org.webjars.npm:picocss__pico:2.1.1")
    runtimeOnly("org.webjars.npm:htmx.org:2.0.11")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:junit-jupiter:1.20.2")
    testImplementation("org.testcontainers:mongodb:1.20.2")
}

tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar") {
    archiveFileName = "inplay.jar" // make dev 가 실행한다
}

// 기본 작업 디렉터리는 modules/api 라 inplay.ml.model-dir 의 상대 경로가 어긋난다.
tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    workingDir = rootProject.projectDir
}
