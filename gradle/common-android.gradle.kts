// VPS Pilot — Android 通用配置
// 各模块通过 apply(from = "${rootProject.projectDir}/gradle/common-android.gradle.kts") 引入

extra["minSdkVersion"] = 29        // Android 10
extra["targetSdkVersion"] = 36     // 最新稳定
extra["compileSdkVersion"] = 36
extra["javaVersion"] = JavaVersion.VERSION_17
