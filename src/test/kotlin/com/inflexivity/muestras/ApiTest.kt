package com.inflexivity.muestras

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiTest {

    /** Cada prueba usa su propia base H2 en memoria. */
    private fun configuracion(llave: String? = null, demo: Boolean = false) = Configuracion(
        urlBaseDeDatos = "jdbc:h2:mem:prueba-${UUID.randomUUID()};DB_CLOSE_DELAY=-1",
        llaveApi = llave,
        datosDemo = demo,
    )

    private fun ApplicationTestBuilder.cliente(): HttpClient = createClient {
        install(ContentNegotiation) { json() }
    }

    private val agua = NuevaMuestra("M-2026-00001", "Agua residual", "Planta norte", "Ana", "2026-12-18T09:30:00")

    @Test
    fun `responde la salud con el motor de base de datos`() = testApplication {
        application { modulo(configuracion()) }
        val salud = cliente().get("/salud").body<Salud>()
        assertEquals("ok", salud.estado)
        assertEquals("h2", salud.baseDeDatos)
    }

    @Test
    fun `guarda, busca y actualiza por folio`() = testApplication {
        application { modulo(configuracion()) }
        val http = cliente()

        val primera = http.post("/muestras") { contentType(ContentType.Application.Json); setBody(listOf(agua)) }
        assertEquals(ResultadoCarga(insertadas = 1, actualizadas = 0), primera.body())

        val segunda = http.post("/muestras") {
            contentType(ContentType.Application.Json)
            setBody(listOf(agua.copy(origen = "Pozo 3")))
        }
        assertEquals(ResultadoCarga(insertadas = 0, actualizadas = 1), segunda.body())

        val muestra = http.get("/muestras/M-2026-00001").body<Muestra>()
        assertEquals("Pozo 3", muestra.origen)
        assertEquals(EstadoMuestra.REGISTRADA, muestra.estado)
    }

    @Test
    fun `cambia el estado de una muestra`() = testApplication {
        application { modulo(configuracion()) }
        val http = cliente()
        http.post("/muestras") { contentType(ContentType.Application.Json); setBody(listOf(agua)) }

        val cambiada = http.patch("/muestras/M-2026-00001/estado") {
            contentType(ContentType.Application.Json)
            setBody(CambioEstado(EstadoMuestra.EN_ANALISIS))
        }.body<Muestra>()
        assertEquals(EstadoMuestra.EN_ANALISIS, cambiada.estado)

        val enAnalisis = http.get("/muestras?estado=en_analisis").body<List<Muestra>>()
        assertEquals(listOf("M-2026-00001"), enAnalisis.map { it.folio })
    }

    @Test
    fun `carga el csv que exporta la app de etiquetas`() = testApplication {
        application { modulo(configuracion()) }
        val csv = "\uFEFFfolio,tipo_muestra,origen,analista,fecha,copias\n" +
            "M-2026-00001,Agua,\"Planta norte, línea 2\",Ana,2026-12-17 09:05,2\n" +
            "M-2026-00002,Suelo,,Ana,2026-12-18 10:05,1\n"
        val respuesta = cliente().post("/muestras/csv") { contentType(ContentType.Text.CSV); setBody(csv) }
        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals(ResultadoCarga(insertadas = 2, actualizadas = 0), respuesta.body())
    }

    @Test
    fun `rechaza datos invalidos con un mensaje claro`() = testApplication {
        application { modulo(configuracion()) }
        val respuesta = cliente().post("/muestras") {
            contentType(ContentType.Application.Json)
            setBody(listOf(agua.copy(fecha = "ayer")))
        }
        assertEquals(HttpStatusCode.BadRequest, respuesta.status)
        assertTrue(respuesta.body<ErrorApi>().error.contains("Fecha inválida"))
    }

    @Test
    fun `devuelve 404 si el folio no existe`() = testApplication {
        application { modulo(configuracion()) }
        assertEquals(HttpStatusCode.NotFound, cliente().get("/muestras/NO-EXISTE").status)
    }

    @Test
    fun `con llave configurada pide autorizacion`() = testApplication {
        application { modulo(configuracion(llave = "secreto")) }
        val http = cliente()
        assertEquals(HttpStatusCode.Unauthorized, http.get("/muestras").status)
        assertEquals(HttpStatusCode.OK, http.get("/muestras") { bearerAuth("secreto") }.status)
        assertEquals(HttpStatusCode.OK, http.get("/salud").status) // la salud siempre es pública
    }

    @Test
    fun `los datos de demo llenan las estadisticas`() = testApplication {
        application { modulo(configuracion(demo = true)) }
        val estadisticas = cliente().get("/estadisticas?dias=7").body<Estadisticas>()
        assertEquals(36, estadisticas.total)
        assertEquals(7, estadisticas.ultimosDias.size)
        assertEquals(36, estadisticas.porEstado.values.sum())
    }
}
