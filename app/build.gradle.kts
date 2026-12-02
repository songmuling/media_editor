plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val rawVersionName = (project.findProperty("VERSION_NAME") as String?)?.removePrefix("v") ?: "1.0.0"
val parsedVersionCode = (project.findProperty("VERSION_CODE") as String?)?.toIntOrNull() ?: run {
    val parts = rawVersionName.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
    val major = parts.getOrElse(0) { 1 }
    val minor = parts.getOrElse(1) { 0 }
    val patch = parts.getOrElse(2) { 0 }
    major * 10000 + minor * 100 + patch
}
val githubRepo = (project.findProperty("GITHUB_REPO") as String?) ?: ""

android {
    namespace = "com.eldermedia.editor"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.eldermedia.editor"
        minSdk = 24
        targetSdk = 35
        versionCode = parsedVersionCode
        versionName = rawVersionName

        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
    }

    signingConfigs {
        create("release") {
            storeFile = file("release.keystore")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "jianjian123"
            keyAlias = System.getenv("KEY_ALIAS") ?: "jianjian"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "jianjian123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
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

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    implementation(libs.tandroid.lame) {
        exclude(group = "com.android.support")
    }
}
