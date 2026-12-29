plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Firebase-Konfiguration liegt außerhalb des Repos; ohne die Datei baut die App normal, nur ohne Push
if (file("google-services.json").exists()) apply(plugin = libs.plugins.google.services.get().pluginId)

android {
    namespace = "com.challengrapp.challengr"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.challengrapp.challengr"
        minSdk = 26
        targetSdk = 36
        // Release: -Pchallengr.versionCode=26122919 (JJMMTTSS), muss bei jedem Upload steigen
        versionCode = providers.gradleProperty("challengr.versionCode").orNull?.toInt() ?: 1
        versionName = "0.1"
        // Login-Rücksprung von Keycloak: com.challengrapp.challengr:/callback
        manifestPlaceholders["appAuthRedirectScheme"] = "com.challengrapp.challengr"
    }

    // Upload-Schlüssel liegt außerhalb des Repos (~/.gradle/gradle.properties); ohne ihn entsteht ein unsigniertes Release
    val keystore = providers.gradleProperty("challengr.keystore").orNull
    if (keystore != null) signingConfigs.create("release") {
        storeFile = file(keystore)
        storePassword = providers.gradleProperty("challengr.keystorePassword").get()
        keyAlias = providers.gradleProperty("challengr.keyAlias").get()
        keyPassword = providers.gradleProperty("challengr.keyPassword").orNull ?: storePassword
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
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
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.appauth)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.maplibre)
    implementation(libs.play.services.location)
    implementation(libs.play.services.code.scanner)
    implementation(libs.zxing.core)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
