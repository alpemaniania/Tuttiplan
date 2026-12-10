package com.mit3l.tuttiplan.donnees

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.Dispatchers

/**
 * Base de données locale du téléphone (fichier `tuttiplan.db`, privé à l'app).
 *
 * Changer la structure = augmenter [version] ET écrire une migration testée : les données
 * de l'utilisateur ne doivent jamais être effacées par une mise à jour. Le schéma de chaque
 * version est exporté dans `android/schemas/`.
 */
@Database(entities = [CalendrierEntite::class, EvenementEntite::class], version = 1, exportSchema = true)
abstract class BaseTuttiplan : RoomDatabase() {

    abstract fun calendriers(): CalendrierDao

    abstract fun evenements(): EvenementDao

    companion object {
        const val NOM_FICHIER = "tuttiplan.db"

        fun ouvrir(context: Context): BaseTuttiplan =
            configurer(Room.databaseBuilder(context.applicationContext, BaseTuttiplan::class.java, NOM_FICHIER))

        /** Base en mémoire, vidée à la fermeture : pour les tests. */
        fun enMemoire(context: Context): BaseTuttiplan =
            configurer(Room.inMemoryDatabaseBuilder(context.applicationContext, BaseTuttiplan::class.java))

        private fun configurer(builder: Builder<BaseTuttiplan>): BaseTuttiplan = builder
            // SQLite intégré à Android (pas de copie de SQLite dans l'APK).
            .setDriver(AndroidSQLiteDriver())
            // Les requêtes ne bloquent jamais l'affichage.
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    }
}
