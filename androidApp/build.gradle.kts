plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

val releaseCredentials = listOf(
    "Y_MANWA_KEYSTORE", "Y_MANWA_STORE_PASSWORD", "Y_MANWA_KEY_ALIAS", "Y_MANWA_KEY_PASSWORD",
).associateWith { providers.environmentVariable(it).orNull?.takeIf(String::isNotBlank) }
val hasReleaseCredentials = releaseCredentials.values.all { it != null }
check(hasReleaseCredentials || releaseCredentials.values.all { it == null }) { "Incomplete Android release signing configuration" }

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
        if (hasReleaseCredentials) create("distribution") {
            storeFile = file(releaseCredentials.getValue("Y_MANWA_KEYSTORE")!!)
            require(storeFile?.isFile == true) { "Release keystore is not available" }
            storePassword = releaseCredentials.getValue("Y_MANWA_STORE_PASSWORD")
            keyAlias = releaseCredentials.getValue("Y_MANWA_KEY_ALIAS")
            keyPassword = releaseCredentials.getValue("Y_MANWA_KEY_PASSWORD")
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
    }
    buildTypes {
        release {
            // Local release builds are unsigned unless the dedicated distribution key is configured.
            signingConfig = signingConfigs.findByName("distribution")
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
