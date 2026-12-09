import java.util.Properties

// Cloud (Supabase): put SUPABASE_URL and SUPABASE_ANON_KEY in local.properties (never committed).
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.dosis.android"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        // Same applicationId as the watch app so the Wear Data Layer pairs them.
        applicationId = "app.dosis"
        minSdk = libs.versions.minSdkPhone.get().toInt()
        targetSdk = libs.versions.compileSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "SUPABASE_URL", "\"${localProps.getProperty("SUPABASE_URL", "")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${localProps.getProperty("SUPABASE_ANON_KEY", "")}\"")
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // The interaction file built by tools/build_interactions.py, shipped as assets/interactions.tsv.
    sourceSets["main"].assets.srcDir(rootProject.file("data/generated"))
    // Inter, shared with the web app (tools/make_fonts.py).
    sourceSets["main"].res.srcDir(rootProject.file("fonts/res"))
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":sync"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    implementation(libs.play.services.blockstore)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
}
