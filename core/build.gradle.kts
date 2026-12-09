// core : logique métier commune à l'app Android et au serveur (modèle, récurrences, fuseaux,
// détection, conseils). Pur Kotlin JVM : aucune dépendance à Android ni au serveur.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
