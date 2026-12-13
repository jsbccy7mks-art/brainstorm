plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.brainstorm.tv"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.brainstorm.tv"
        minSdk = 24
        targetSdk = 34
        // Each GitHub build number becomes the version code, so a newer download always installs over an older one.
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "0.2.0"
    }

    // One permanent key, so every build can update the previous one without losing players or scores.
    // CI restores it from the BRAINSTORM_KEYSTORE_B64 / BRAINSTORM_KEYSTORE_PASSWORD secrets; without
    // them the build falls back to a throwaway debug key.
    val keystore = rootProject.file("brainstorm.keystore")
    signingConfigs {
        create("brainstorm") {
            if (keystore.exists()) {
                storeFile = keystore
                storeType = "PKCS12"
                storePassword = System.getenv("BRAINSTORM_KEYSTORE_PASSWORD")
                keyAlias = "brainstorm"
                keyPassword = System.getenv("BRAINSTORM_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 makes Compose much faster on TVs.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystore.exists()) signingConfigs.getByName("brainstorm") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    lint {
        checkReleaseBuilds = false
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":engine"))
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.core:core-ktx:1.19.1")
    // Applies the libraries' built-in startup profiles on sideloaded installs.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(platform("androidx.compose:compose-bom:2026.11.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
