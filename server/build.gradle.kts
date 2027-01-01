plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.ktor)
}

group = "com.gentlelady.reborn"
version = "0.0.1"

application {
    mainClass.set("com.gentlelady.reborn.server.ApplicationKt")
    applicationDefaultJvmArgs = listOf("-Dfile.encoding=UTF-8")
}

kotlin {
    jvmToolchain(17)
}

// 배포용 jar: flyway-core 와 flyway-database-postgresql 이 같은 이름의 플러그인 목록 파일을 가져서
// 합치지 않으면 하나가 덮여 마이그레이션 파일을 못 찾는다
tasks.shadowJar {
    mergeServiceFiles()
}

tasks.test {
    // 테스트는 개발 파일과 운영 환경변수를 모두 무시한다.
    environment("APP_ENV", "test")
}

dependencies {
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.auth)
    implementation(libs.ktor.server.auth.jwt)

    implementation(libs.hikaricp)
    implementation(libs.postgresql)
    implementation(libs.flyway.core)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.logback.classic)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.kotlin.test)
}
