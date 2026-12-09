package com.mit3l.tuttiplan.server

import com.mit3l.tuttiplan.core.Projet
import io.ktor.http.ContentType
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing

/** Point d'entrée : le port est lu dans la variable d'environnement PORT (8080 par défaut). */
fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    embeddedServer(Netty, port = port, module = Application::module).start(wait = true)
}

/** Configuration de l'application, séparée de main() pour pouvoir la tester sans réseau. */
fun Application.module() {
    routing {
        // Utilisé par la supervision (Zabbix) et le déploiement (retour arrière si KO).
        // Vérifiera aussi la base et Zitadel quand ils seront branchés (jalon 3).
        get("/health") {
            call.respondText(
                """{"statut":"ok","service":"${Projet.NOM}","versionApi":${Projet.VERSION_API}}""",
                ContentType.Application.Json,
            )
        }
    }
}
