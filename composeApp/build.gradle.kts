import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:data"))
            implementation(project(":core:designsystem"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.ui)
            implementation(compose.animation)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.kotlinx.coroutines.android)
        }
    }
}

android {
    namespace = "com.pocketbox.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.pocketbox.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 10
        versionName = "1.8.0"

        // 应用名由 resValue 生成，不放 res/values/strings.xml：
        // 本机 DLP 会把 .xml 加密成密文写进仓库，CI 上 aapt2 报 "Content is not allowed in prolog"。
        resValue("string", "app_name", "工具盒")

        // 只打 ARM：Compose 会带一份 androidx.graphics.path 的 native 库，
        // 4 个 ABI 合计多占几百 KB，而本项目只侧载到手机上用。
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        getByName("release") {
            // 体积主要就是 dex：未压缩 20MB，占了整个包的 95%。
            // 打开代码压缩 + 资源压缩后只保留真正被调用到的类。
            isMinifyEnabled = true
            isShrinkResources = true
            // 复用 debug 签名：侧载安装、覆盖升级都不用换钥匙。
            // debug 变体在 ART 上是可调试进程，很多优化被关掉，滚动会明显掉帧，
            // 所以日常自用也走 release。
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/*.version",
            "/META-INF/*.kotlin_module",
            "/META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            "/META-INF/LICENSE*",
            "/META-INF/NOTICE*",
            "/META-INF/*.txt",
            "DebugProbesKt.bin",
            "kotlin-tooling-metadata.json",
            // 没有用 kotlin-reflect：这些 builtins 是它的运行期数据，留着也没人读
            "kotlin/**",
        )
    }
}
