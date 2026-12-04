import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            api(compose.runtime)
            api(compose.foundation)
            api(compose.ui)
            api(compose.animation)
            implementation(libs.kotlinx.coroutines.core)
            // 组件层整体改为 Miuix（HyperOS 风格）：文字、卡片、行、按钮、开关、
            // 分段控件、导航栏、标题栏都由它提供，本地只保留图表与业务浮层
            api(libs.miuix.ui)
            // 液态玻璃：haze 负责「抓取背后的内容做真实模糊」，材质与高光由 CouiGlass.kt 叠。
            // 用 api 暴露，因为 HazeState 出现在 LocalHazeState 的公开签名里。
            api(libs.haze)
            implementation(project(":core:model"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }
    }
}

android {
    namespace = "com.pocketbox.core.designsystem"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
