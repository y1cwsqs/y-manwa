import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

val appMetaSource =
    rootProject.file("shared/src/commonMain/kotlin/com/liar/jmcomicplus/AppMeta.kt").readText()
val appName = Regex("""APP_NAME\s*=\s*"([^"]+)""").find(appMetaSource)!!.groupValues[1]
val appVersion = Regex("""APP_VERSION\s*=\s*"([^"]+)""").find(appMetaSource)!!.groupValues[1]
val appVersionCode = Regex("""APP_VERSION_CODE\s*=\s*(\d+)""").find(appMetaSource)!!.groupValues[1].toInt()

kotlin {

    android {
        namespace = "com.liar.jmcomicplus.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->

        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.ui.backhandler)
            implementation(libs.compose.materialIconsCore)
            implementation(libs.compose.materialIconsExtended)

            implementation(libs.compose.components.resources)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.navigation.compose)

            implementation(libs.ktor.client.core)

            implementation(libs.coroutines.core)

            implementation(libs.kotlinx.serialization.json)

            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)

            implementation(libs.cryptography.core)
            implementation(libs.cryptography.provider.optimal)

            implementation(libs.material.kolor)

            implementation(libs.sqldelight.runtime)

            implementation("com.squareup.okio:okio:3.15.0")
            implementation("no.synth:kmp-zip:0.15.0")
            implementation("no.synth:kmp-zip-okio:0.15.0")
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.sqldelight.android.driver)
            implementation("androidx.webkit:webkit:1.12.1")
            implementation("androidx.media3:media3-exoplayer:1.5.1")
            implementation("androidx.media3:media3-ui:1.5.1")
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native.driver)
        }
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.client.cio)
                implementation(libs.sqldelight.sqlite.driver)

                implementation(libs.coroutines.swing)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

sqldelight {
    databases {
        create("AppDatabase") {
            packageName.set("com.liar.jmcomicplus.data.local.db")
        }
    }
}

compose.resources {
    packageOfResClass = "com.liar.jmcomicplus.generated.resources"
}

compose.desktop {
    application {
        mainClass = "com.liar.jmcomicplus.DesktopMain"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb)

            modules("java.sql")

            packageName = appName

            packageVersion = appVersion
            description = "JMComic Plus - cross-platform comic reader"
            vendor = "Liar"

            windows {
                iconFile.set(project.file("icons/app.ico"))
                menuGroup = "JMComicPlus"
            }
            macOS {
                iconFile.set(project.file("icons/app.icns"))
                bundleID = "com.liar.jmcomicplus"
            }
            linux {
                iconFile.set(project.file("icons/app.png"))
            }
        }
    }
}
