plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.healthmother"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.healthmother"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Tells Room where to write the schema JSON files.
        // app/schemas/com.example.healthmother.AppDatabase/1.json is created
        // on first build and acts as your migration baseline for future versions.
        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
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
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    packagingOptions {
        resources {
            excludes += setOf("META-INF/NOTICE.md", "META-INF/LICENSE.md")
        }
    }

}

dependencies {
    // ── AndroidX core ─────────────────────────────────────────
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)

    // ── Navigation Component ──────────────────────────────────
    implementation("androidx.navigation:navigation-fragment:2.7.7")
    implementation("androidx.navigation:navigation-ui:2.7.7")

    // ── Material + ViewPager2 ─────────────────────────────────
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.viewpager2:viewpager2:1.1.0")

    // ── Room (SQLite ORM) ─────────────────────────────────────
    // runtime: the actual Room library used at runtime
    // compiler: annotation processor that generates DAO implementations
    // Room removed — app now uses ML-only pipeline (no local DB)

    // ── Lifecycle (LiveData + ViewModel) ──────────────────────
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.8.0")
    implementation("androidx.lifecycle:lifecycle-livedata:2.8.0")

    // ── Gson (JSON serialisation for JSON columns in Room) ────
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("androidx.biometric:biometric:1.2.0-alpha05")
    // ── bcrypt (PIN hashing for local authentication) ─────────
    implementation("at.favre.lib:bcrypt:0.10.2")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.17.0")

    // ── Tests ─────────────────────────────────────────────────
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}