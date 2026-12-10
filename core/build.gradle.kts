// core : logique métier commune à l'app Android et au serveur (modèle, récurrences, fuseaux,
// détection, conseils). Pur Kotlin JVM : aucune dépendance à Android ni au serveur.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.ical4j)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// Couverture de code : part des lignes de core exécutées par les tests.
// `./gradlew :core:koverHtmlReport` -> core/build/reports/kover/html/index.html
kover {
    reports {
        verify {
            rule("Couverture minimale de core") {
                minBound(80)
            }
        }
    }
}
