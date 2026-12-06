plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)

    implementation(libs.androidx.core.ktx)
}

android {
    namespace = "com.liar.jmcomicplus"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.liar.jmcomicplus.manwa"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()

        ndk {
            abiFilters += "arm64-v8a"
        }

        versionCode = run {
            val src = rootProject.file("shared/src/commonMain/kotlin/com/liar/jmcomicplus/AppMeta.kt").readText()
            Regex("APP_VERSION_CODE\\s*=\\s*(\\d+)").find(src)!!.groupValues[1].toInt()
        }
        versionName = run {
            val src = rootProject.file("shared/src/commonMain/kotlin/com/liar/jmcomicplus/AppMeta.kt").readText()
            Regex("APP_VERSION\\s*=\\s*\"([^\"]+)\"").find(src)!!.groupValues[1]
        }
    }
    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // 完整重建时 strip libmihomo.so(64MB) 会卡死，debug 构建直接保留全部符号跳过 strip
            keepDebugSymbols += "**"
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            // 用 debug 签名，保证 CI 产出的 APK 可直接安装（Gradle 会自动生成 debug keystore）。
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }
}
