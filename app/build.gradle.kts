plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
    alias(libs.plugins.google.firebase.crashlytics)
}

// Firebase Remote Config is optional at build time: drop your google-services.json into app/
// and the plugin is applied automatically. Without it the app runs on the bundled content.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

android {
    namespace = "com.mainsystem.bottomsup"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.mainsystem.bottomsup"
        minSdk = 24
        targetSdk = 37
        versionCode = 3
        versionName = "1.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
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

// Output file names: bottoms-up-android-v<versionName>.apk / .aab
// AGP has no public API for this, so it uses AGP's own output properties (checked on AGP 9.5.3).
// Debug and release still land in separate folders (build/outputs/apk/debug, .../release, ...).
val outputBaseName = "bottoms-up-android-v${android.defaultConfig.versionName}"

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            (output as? com.android.build.api.variant.impl.VariantOutputImpl)
                ?.outputFileName?.set("$outputBaseName.apk")
        }
    }
}

// Registered in afterEvaluate so it runs after AGP has set its own bundle path.
afterEvaluate {
    tasks.withType<com.android.build.gradle.internal.tasks.FinalizeBundleTask>().configureEach {
        val variant = name.removePrefix("sign").removeSuffix("Bundle").replaceFirstChar { it.lowercase() }
        finalBundleFile.set(layout.buildDirectory.file("outputs/bundle/$variant/$outputBaseName.aab"))
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.config)
    implementation(libs.firebase.database)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.messaging)
    implementation(libs.zxing.core)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}
