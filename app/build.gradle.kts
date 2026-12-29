plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.kidstracer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.kidstracer"
        // 24 (Android 7) is the lowest that a speech library for phones with 16 KB memory pages supports.
        minSdk = 24
        // Google Play asks for 36 since 31 August 2026.
        targetSdk = 36
        // The GitHub build number, so two test builds can be told apart on a phone.
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.0.$build"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        // Phones, and 64-bit emulators. The emulator of the screen tests is a 32-bit PC.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") + if (System.getenv("SCREEN_TESTS") != null) listOf("x86") else emptyList() }
    }

    buildTypes {
        debug {
            // Emulator -> host machine. For a real phone, set the server address in the app's
            // parent settings (e.g. http://192.168.x.x:8000) or use an https URL.
            buildConfigField("String", "MATH_API_BASE_URL", "\"http://10.0.2.2:8000\"")
        }
        release {
            // TODO: replace with your deployed https backend before any release build.
            buildConfigField("String", "MATH_API_BASE_URL", "\"https://math-api.example.invalid\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.15" // the one for Kotlin 1.9.25
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Android Core
    implementation("androidx.core:core-ktx:1.12.0")
    // Runs the small speech model that hears Kannada words on the phone itself.
    // 1.21.1 is the first one made for 16 KB memory pages. The newest ones are twice as large and ask for one more permission.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")
    implementation("androidx.activity:activity-compose:1.8.0")

    // Jetpack Compose
    implementation(platform("androidx.compose:compose-bom:2023.10.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    // ViewModel
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.6.2")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.1")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013") // android.jar org.json is stubbed in JVM tests
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0") // older ones cannot run on Android 16
    androidTestImplementation(platform("androidx.compose:compose-bom:2023.10.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    // Debug
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}