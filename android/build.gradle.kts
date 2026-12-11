// android : application Tuttiplan. Le plugin Android 9 intègre Kotlin : pas de plugin Kotlin à part.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // Les écrans sont des objets sérialisables : la pile de navigation survit à l'arrêt de l'app.
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room3)
}

// Schéma de la base exporté à chaque version (fichiers JSON versionnés dans Git) :
// sert à écrire et tester les migrations quand la structure change.
room3 {
    schemaDirectory("$projectDir/schemas")
}

android {
    namespace = "com.mit3l.tuttiplan"
    // API utilisée pour compiler : exigée par les bibliothèques Compose récentes.
    // targetSdk (comportement de l’app sur le téléphone) reste à 36 pour l’instant.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // Identifiant DÉFINITIF de l'app (impossible à changer après publication sur le Play Store).
        applicationId = "com.mit3l.tuttiplan"
        minSdk = 26 // Android 8.0 : couvre la quasi-totalité des téléphones en service
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.1"
    }

    // Deux variantes de distribution (voir ARCHITECTURE.md) :
    //  - foss : 100 % libre (GitHub, F-Droid), notifications via ntfy
    //  - play : Play Store, notifications via Firebase
    flavorDimensions += "distribution"
    productFlavors {
        create("foss") {
            dimension = "distribution"
        }
        create("play") {
            dimension = "distribution"
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        // Robolectric a besoin des ressources de l'app pour les tests sur l'ordinateur.
        unitTests.isIncludeAndroidResources = true
    }

    androidResources {
        // Permet de choisir la langue de l'app dans les réglages d'Android 13+, indépendamment du téléphone.
        generateLocaleConfig = true
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.kotlinx.serialization.core)

    implementation(libs.room3.runtime)
    ksp(libs.room3.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.datastore.preferences)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
