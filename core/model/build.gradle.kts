plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // VpnEngine 接口暴露 StateFlow，需要 coroutines 核心
    api(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
