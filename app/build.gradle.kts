import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.google.services) apply false
}

// Firebase isteğe bağlıdır: dosya yoksa uygulama bildirim sunucusu olmadan derlenir ve çalışır.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun setting(name: String): String? =
    (local.getProperty(name) ?: System.getenv(name))?.trim()?.takeIf { it.isNotEmpty() }

android {
    namespace = "com.santra.skor"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.santra.skor"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += "arm64-v8a" }
        resourceConfigurations += "tr"
        val server = setting("SANTRA_SERVER_URL").orEmpty().replace("\\", "").replace("\"", "")
        buildConfigField("String", "SERVER_URL", "\"$server\"")
    }

    signingConfigs {
        // Kişisel kurulum anahtarı: her derleme aynı imzayı taşır, APK üstüne güncellenir.
        // Mağazada yayımlamak için kendi gizli anahtarını SANTRA_KEYSTORE* ile ver.
        create("personal") {
            storeFile = file(setting("SANTRA_KEYSTORE") ?: "santra-personal.jks")
            storePassword = setting("SANTRA_KEYSTORE_PASSWORD") ?: "santra-personal"
            keyAlias = setting("SANTRA_KEY_ALIAS") ?: "santra"
            keyPassword = setting("SANTRA_KEY_PASSWORD") ?: setting("SANTRA_KEYSTORE_PASSWORD") ?: "santra-personal"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            ndk { abiFilters += "x86_64" } // emülatör
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("personal")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.splash)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
}
