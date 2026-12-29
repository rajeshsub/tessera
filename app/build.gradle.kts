plugins {
    id("tessera.android.application")
    id("tessera.android.compose")
    id("tessera.hilt")
}

android {
    namespace = "io.github.rajeshsub.tessera"

    defaultConfig {
        applicationId = "io.github.rajeshsub.tessera"
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    // Compressed code makes the download about a third of the size.
    packaging.dex.useLegacyPackaging = true

    flavorDimensions += "dist"
    productFlavors {
        create("foss") {
            dimension = "dist"
        }
        create("play") {
            dimension = "dist"
        }
    }

    testOptions.unitTests.isIncludeAndroidResources = true

    buildTypes {
        // Installs beside a release and never replaces it, because each keeps its own vault.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":feature:vault"))
    implementation(project(":data:vault"))
    implementation(project(":core:model"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.hilt.work)
    implementation(libs.timber)

    ksp(libs.hilt.extensions.compiler)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.androidx.navigation.compose)

    "playImplementation"(libs.play.services.wearable)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)
}
