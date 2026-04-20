// -------- AI usage (prompts) --------
// Prompt: "make sure this is runable" / "fix dependencies" → compileSdk/targetSdk, dependency aliases (compose.ui, room, etc.).
// Prompt: "Connect to SQLite database... MVVM" → Room runtime, ktx, compiler; KSP plugin.
// Prompt: "implement the following tables" → RecyclerView, ConstraintLayout, AppCompat, Material (for XML/Compose).
// Prompt: "i deleted the example folder... configure in yourapp" → namespace = "com.yourapp", applicationId = "com.yourapp".
// Prompt: "Cannot locate tasks that match ':app:testClasses' as task 'testClasses' not found" → Register testClasses to compile unit tests (Android plugin does not add it; Java plugin does).

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.yourapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "edu.UC3M.whereuat"
        minSdk = 24
        targetSdk = 36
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
        // Pin Java language level for consistent compiler behavior across machines.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    // Force Gradle/Kotlin to use JDK 17 regardless of local default JDK.
    jvmToolchain(17)
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:34.11.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    
    // Icons
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.play.services.maps)
    implementation(libs.maps.compose)
    
    // Google Maps & Places
    implementation(libs.google.maps)
    implementation(libs.google.places)
    implementation(libs.google.maps.compose)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.cardview)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.compose.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.animated.vector.drawable)
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-storage")
    implementation(libs.okhttp)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Android plugin does not create testClasses (Java plugin does). Add it so Run Configurations or scripts that run :app:testClasses succeed.
tasks.register("testClasses") {
    dependsOn("compileDebugUnitTestKotlin")
    group = "verification"
    description = "Compiles unit test sources (alias for compileDebugUnitTestKotlin). Use testDebugUnitTest to run tests."
}
