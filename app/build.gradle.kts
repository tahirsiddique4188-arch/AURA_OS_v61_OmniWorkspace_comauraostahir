plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Automatically injected by Oasis/Titan CI (-PTITAN_UPDATE_REPO="owner/repo")
val titanUpdateRepo = providers.gradleProperty("TITAN_UPDATE_REPO")
    .orElse("tahirsiddique4188-arch/AURA_OS")
    .get()
    .trim()
    .ifBlank { "tahirsiddique4188-arch/AURA_OS" }

val auraBuildStamp = providers.gradleProperty("AURA_BUILD_STAMP")
    .orElse("")
    .get()
    .trim()

android {
    namespace = "com.auraos.tahir"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.auraos.tahir"
        minSdk = 24
        targetSdk = 35
        versionCode = 21
        versionName = "6.2"

        buildConfigField("String", "UPDATE_REPO", "\"$titanUpdateRepo\"")
        buildConfigField("String", "BUILD_STAMP", "\"$auraBuildStamp\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
