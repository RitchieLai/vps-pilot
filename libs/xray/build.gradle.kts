plugins {
    alias(libs.plugins.android.library)
}

/**
 * Xray 内核打包模块。
 *
 * 存在原因：AGP 不支持 Library 模块直接依赖本地 .aar 文件
 * （报错 "Direct local .aar file dependencies are not supported when building an AAR"）。
 *
 * 解法：把 libv2ray.aar 作为本模块的依赖，其他模块依赖本模块即可。
 * 这样 AAR 里的 classes 与 .so 能正确打包进上层 AAR/APK。
 *
 * 注意：本模块仅做打包，不含任何源码。
 */
android {
    namespace = "com.vpspilot.libs.xray"
    compileSdk = 36

    defaultConfig {
        minSdk = 29

        // 仅保留 ARM64
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(files("../libv2ray.aar"))
}
