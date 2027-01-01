import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinAndroid)
    alias(libs.plugins.composeCompiler)
}

val dev = Properties().apply {
    rootProject.file("development.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}
val devRef = dev.getProperty("DEV_PROJECT_REF", "").trim()
val devKey = dev.getProperty("DEV_PUBLISHABLE_KEY", "").trim()
val productionRef = "nrvtiiujwjseddfhgdmv"
val productionKey = "sb_publishable_fGZPHXTXJOHk5l20jdWwbQ_s5cICiMu"
val configured = devRef.isNotEmpty() || devKey.isNotEmpty()
if (configured) {
    check(devRef.matches(Regex("[a-z0-9]{20}")) && devRef != productionRef) { "개발 전용 프로젝트 ID를 입력하세요." }
    check(devKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]+")) && devKey != productionKey) {
        "개발 프로젝트의 공개 키만 입력하세요."
    }
}

android {
    namespace = "com.gentlelady.reborn.androidApp"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.gentlelady.reborn.androidApp"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"

        // 소셜 로그인 키는 local.properties (git 에 안 올라감)
        val keys = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
        fun key(name: String) = "\"${keys.getProperty(name, "").trim()}\""
        buildConfigField("String", "NAVER_CLIENT_ID", key("NAVER_CLIENT_ID"))
        buildConfigField("String", "NAVER_CLIENT_SECRET", key("NAVER_CLIENT_SECRET"))
        buildConfigField("String", "SERVER_URL", key("SERVER_URL"))
        buildConfigField("String", "SUPABASE_URL", "\"https://$productionRef.supabase.co\"")
        buildConfigField("String", "SUPABASE_KEY", "\"$productionKey\"")
        manifestPlaceholders["loginScheme"] = "com.gentlelady.reborn"
        manifestPlaceholders["appLabel"] = "Reborn"
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".dev"
            manifestPlaceholders["loginScheme"] = "com.gentlelady.reborn.dev"
            manifestPlaceholders["appLabel"] = "Reborn 개발"
            val authUrl = if (configured) "https://$devRef.supabase.co" else "https://unconfigured.invalid"
            buildConfigField("String", "SERVER_URL", "\"http://10.0.2.2:18080\"")
            buildConfigField("String", "SUPABASE_URL", "\"$authUrl\"")
            buildConfigField("String", "SUPABASE_KEY", "\"$devKey\"")
        }
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(projects.shared)
    implementation(projects.composeApp)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtimeCompose)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.koin.core)
    implementation(libs.koin.androidx.compose)
    implementation(libs.naver.oauth)
    implementation(libs.androidx.browser)


    debugImplementation(libs.compose.uiTooling)
}
