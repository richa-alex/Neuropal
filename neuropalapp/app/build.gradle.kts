plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
    id("kotlin-parcelize")
    id("org.jetbrains.kotlin.plugin.serialization") version "1.9.10"
}

android {
    namespace = "com.example.neuropal"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.neuropal"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14" // ✅ latest stable for Compose 1.7.x
    }

    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    // Core Android
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")

    // ✅ Firebase (BOM manages versions automatically)
    implementation(platform("com.google.firebase:firebase-bom:33.1.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    // ✅ Jetpack Compose BOM
    implementation(platform("androidx.compose:compose-bom:2024.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.material3:material3:1.2.0")
    implementation("androidx.compose.foundation:foundation") // For HorizontalPager

    // ✅ Navigation Compose (explicit version needed!)
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // ✅ Activity Compose integration
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.material:material-icons-extended:1.5.0")

    // ✅ Extra libraries
    implementation("com.airbnb.android:lottie-compose:6.4.0") // Lottie animations
    implementation("io.github.boguszpawlowski.composecalendar:composecalendar:1.1.0")

// Add Moshi dependencies
    implementation ("com.squareup.moshi:moshi:1.15.1") // Latest version as of now
    implementation ("com.squareup.moshi:moshi-kotlin:1.15.1") // For Kotlin data class support

    //Okhttp
    implementation("com.squareup.okhttp3:okhttp:4.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")

    //Samsung
    implementation(files("libs/samsung-health-data-api-1.0.0.aar"))
    implementation("org.jetbrains.kotlin:kotlin-parcelize-runtime:1.9.10")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.6.2")

    // Wearable support
    implementation("com.google.android.gms:play-services-wearable:18.1.0")
    
    // Location services
    implementation("com.google.android.gms:play-services-location:21.0.1")
    
    // Kotlinx Serialization for wear data
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.0")

}
