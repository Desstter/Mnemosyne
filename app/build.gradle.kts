plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// --- CI/CD: values injected by GitHub Actions environment ---
val ciVersionCode  = System.getenv("VERSION_CODE")?.toIntOrNull()
val ciVersionName  = System.getenv("VERSION_NAME")
val ciKeystorePath = System.getenv("KEYSTORE_PATH")
val ciKeystorePass = System.getenv("KEYSTORE_PASSWORD")
val ciKeyAlias     = System.getenv("KEY_ALIAS")
val ciKeyPass      = System.getenv("KEY_PASSWORD")

android {
    namespace = "com.mnemosyne.app"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.mnemosyne.app"
        minSdk = 26
        targetSdk = 36
        versionCode = ciVersionCode ?: 1
        versionName = ciVersionName ?: "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            // In CI the keystore is restored from a secret; locally fall back to the
            // dev keystore (gitignored) so release builds keep the same signing identity.
            if (ciKeystorePath != null) {
                storeFile     = file(ciKeystorePath)
                storePassword = ciKeystorePass
                keyAlias      = ciKeyAlias
                keyPassword   = ciKeyPass
            } else {
                storeFile     = file("release-key.keystore")
                storePassword = "123456"
                keyAlias      = "release"
                keyPassword   = "123456"
            }
        }
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    implementation(project(":core:security"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":navigation"))
    implementation(project(":sync"))
    implementation(project(":feature:capture"))
    implementation(project(":feature:chat"))
    implementation(project(":feature:timeline"))
    implementation(project(":feature:entry"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:graph"))
    implementation(project(":feature:insights"))
    implementation(project(":feature:search"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:auth"))

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.biometric)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
