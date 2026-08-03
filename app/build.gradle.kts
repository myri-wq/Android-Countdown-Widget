plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.countdown.widget"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.countdown.widget"
        // Android 11 (API 30) is the project's hard floor.
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // Signed with the debug keystore so the shrunk release build is
            // directly installable for hands-on testing. This is a debug key:
            // it is not a distributable signing identity, and a real release
            // needs its own keystore before it can ship or be updated in place.
            signingConfig = signingConfigs.getByName("debug")

            isMinifyEnabled = true
            // Drops unreferenced resources once R8 has told it which ones the
            // shrunk code still reaches. Requires isMinifyEnabled.
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            ndk {
                // The only native code here is libandroidx.graphics.path.so,
                // shipped for four ABIs. Release targets 64-bit ARM only, which
                // is every Play-supported phone this app is aimed at; the 32-bit
                // and x86 copies are dead weight in a single-APK release.
                abiFilters += "arm64-v8a"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
    }

    // Kotlin-only source tree; no java/ dir in this project.
    sourceSets["main"].java.srcDirs("src/main/kotlin")
    sourceSets["test"].java.srcDirs("src/test/kotlin")
    sourceSets["androidTest"].java.srcDirs("src/androidTest/kotlin")

    // MigrationTestHelper loads the exported schema JSON through the asset
    // manager, so the committed schemas must be visible as test assets.
    sourceSets["test"].assets.srcDirs("$projectDir/schemas")

    testOptions {
        unitTests {
            // Robolectric needs Android resources available to unit tests.
            isIncludeAndroidResources = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // Bundled license/metadata files from the AndroidX artifacts. They
            // are build metadata, not runtime resources; nothing loads them.
            excludes += "/META-INF/*.version"
            excludes += "/META-INF/androidx/**"
            excludes += "/META-INF/{LICENSE,LICENSE.txt,NOTICE,NOTICE.txt}"
            excludes += "/kotlin-tooling-metadata.json"
            excludes += "/DebugProbesKt.bin"
        }
    }
}

// Export the Room schema so future migrations can be written and verified
// against a committed baseline.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Jetpack Compose - in-app UI
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Jetpack Glance - home screen app widget
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Room - local persistence
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Local JVM tests. Room DAO tests run against a real in-memory SQLite via
    // Robolectric, so they need no emulator.
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
}
