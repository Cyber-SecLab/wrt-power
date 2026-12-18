plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.seclab.wrtpower"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.seclab.wrtpower"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "1.5"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 用 debug 签名，方便直接安装
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += listOf("META-INF/*", "META-INF/versions/*/OSGI-INF/**") }
}

dependencies {
    implementation("com.github.mwiede:jsch:0.2.21")
    // Android 自带加密库不支持 ed25519 / curve25519 / chacha20，路由器 dropbear 需要
    implementation("org.bouncycastle:bcprov-jdk18on:1.79")
}
