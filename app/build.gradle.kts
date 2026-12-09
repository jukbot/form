import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.form"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    buildToolsVersion = "37.0.0"
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "app.form.kiosk"
        minSdk = 30
        targetSdk = 35
        versionCode = 4
        versionName = "1.0.2"

        val buildDayEpochMs = (System.currentTimeMillis() / 86_400_000L) * 86_400_000L
        buildConfigField("long", "BUILD_TIME_MS", "${buildDayEpochMs}L")

        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    androidResources {
        localeFilters += listOf("en", "th")
    }

    signingConfigs {
        val storePath = (project.findProperty("FORM_RELEASE_STORE_FILE") as String?)
            ?: System.getenv("FORM_RELEASE_STORE_FILE")
        if (!storePath.isNullOrBlank() && file(storePath).exists()) {
            create("release") {
                storeFile = file(storePath)
                storePassword = (project.findProperty("FORM_RELEASE_STORE_PASSWORD") as String?)
                    ?: System.getenv("FORM_RELEASE_STORE_PASSWORD") ?: ""
                keyAlias = (project.findProperty("FORM_RELEASE_KEY_ALIAS") as String?)
                    ?: System.getenv("FORM_RELEASE_KEY_ALIAS") ?: ""
                keyPassword = (project.findProperty("FORM_RELEASE_KEY_PASSWORD") as String?)
                    ?: System.getenv("FORM_RELEASE_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val releaseSigning = signingConfigs.findByName("release")
            val allowDebugFallback = (project.findProperty("allowDebugReleaseSigning") as String?)
                ?.equals("true", ignoreCase = true) == true
            val buildingRelease = gradle.startParameter.taskNames.any {
                it.contains("Release", ignoreCase = true)
            }
            if (releaseSigning == null && buildingRelease && !allowDebugFallback) {
                throw GradleException(
                    "Release signing config is missing. Set FORM_RELEASE_STORE_FILE/PASSWORD/KEY_ALIAS/KEY_PASSWORD " +
                        "(or pass -PallowDebugReleaseSigning=true for local unsigned verification).",
                )
            }
            signingConfig = releaseSigning ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    packaging {
        // Keep DEX and native .so uncompressed for zero-copy mmap on Android 11+ (faster cold-start & lower dirty RAM).
        dex {
            useLegacyPackaging = false
        }
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/versions/**",
                "DebugProbesKt.bin",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeCompiler {
        stabilityConfigurationFiles.add(layout.projectDirectory.file("compose-stability.conf"))
        includeSourceInformation = false
        includeTraceMarkers = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.useJUnitPlatform()
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core-model"))
    implementation(project(":core-hal"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)
    implementation(libs.zip4j)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testRuntimeOnly(libs.junit.vintage.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}
