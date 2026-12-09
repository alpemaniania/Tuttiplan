package com.mit3l.tuttiplan.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HealthTest {
    @Test
    fun `health répond 200 avec le statut ok en JSON`() = testApplication {
        application { module() }

        val reponse = client.get("/health")

        assertEquals(HttpStatusCode.OK, reponse.status)
        assertTrue(reponse.contentType()?.match(ContentType.Application.Json) == true)
        assertTrue(reponse.bodyAsText().contains(""""statut":"ok""""))
    }

    @Test
    fun `une adresse inconnue répond 404`() = testApplication {
        application { module() }

        assertEquals(HttpStatusCode.NotFound, client.get("/inconnue").status)
    }
}
