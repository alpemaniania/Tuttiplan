pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Les dépôts sont déclarés ici seulement : un module ne peut pas en ajouter en douce.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "tuttiplan"

include(":core", ":server")

// L'app Android demande le SDK Android. Sur une machine sans SDK (conteneur Docker de test,
// par exemple), on peut l'exclure avec : ./gradlew -PsansAndroid ...
if (!providers.gradleProperty("sansAndroid").isPresent) {
    include(":android")
}
