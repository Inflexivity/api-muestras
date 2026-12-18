package com.inflexivity.muestras

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.bearer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

/**
 * Todo se configura con variables de entorno; sin ninguna, arranca con H2 en memoria y datos de ejemplo.
 */
data class Configuracion(
    val puerto: Int = 8080,
    val urlBaseDeDatos: String = "jdbc:h2:mem:muestras;DB_CLOSE_DELAY=-1",
    val usuarioBaseDeDatos: String? = null,
    val claveBaseDeDatos: String? = null,
    /** Si se define, las rutas de muestras piden `Authorization: Bearer <llave>`. */
    val llaveApi: String? = null,
    val datosDemo: Boolean = true,
) {
    companion object {
        fun desdeEntorno(entorno: Map<String, String> = System.getenv()): Configuracion {
            val url = entorno["DB_URL"]
            return Configuracion(
                puerto = entorno["PUERTO"]?.toIntOrNull() ?: 8080,
                urlBaseDeDatos = url ?: Configuracion().urlBaseDeDatos,
                usuarioBaseDeDatos = entorno["DB_USUARIO"],
                claveBaseDeDatos = entorno["DB_CLAVE"],
                llaveApi = entorno["API_LLAVE"]?.takeIf { it.isNotBlank() },
                // Con una base real, los datos de ejemplo solo se cargan si se piden.
                datosDemo = entorno["DEMO"]?.toBooleanStrictOrNull() ?: (url == null),
            )
        }
    }
}

const val AUTH_LLAVE = "llave-api"

fun main() {
    val config = Configuracion.desdeEntorno()
    embeddedServer(Netty, port = config.puerto, host = "0.0.0.0") { modulo(config) }.start(wait = true)
}

fun Application.modulo(config: Configuracion = Configuracion()) {
    val log = LoggerFactory.getLogger("api-muestras")
    val repositorio = RepositorioMuestras(conectar(config))
    if (config.datosDemo) runBlocking { repositorio.sembrarDemo() }

    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true; prettyPrint = false })
    }
    install(CallLogging)
    // Para que el panel de Flutter web pueda llamar a la API desde el navegador.
    install(CORS) {
        anyHost()
        allowHeader(HttpHeaders.ContentType)
        allowHeader(HttpHeaders.Authorization)
        allowMethod(HttpMethod.Patch)
    }
    install(StatusPages) {
        exception<SolicitudInvalida> { call, e -> call.respond(HttpStatusCode.BadRequest, ErrorApi(e.message ?: "Solicitud inválida")) }
        exception<NoEncontrada> { call, e -> call.respond(HttpStatusCode.NotFound, ErrorApi(e.message ?: "No encontrada")) }
        // Ktor envuelve en BadRequestException el JSON que no se puede leer.
        exception<BadRequestException> { call, e ->
            call.respond(HttpStatusCode.BadRequest, ErrorApi("Cuerpo inválido: ${e.cause?.message ?: e.message}"))
        }
        exception<SerializationException> { call, e ->
            call.respond(HttpStatusCode.BadRequest, ErrorApi("JSON inválido: ${e.message}"))
        }
        exception<Throwable> { call, e ->
            log.error("Error no controlado", e)
            call.respond(HttpStatusCode.InternalServerError, ErrorApi("Error interno"))
        }
    }
    config.llaveApi?.let { llave ->
        install(Authentication) {
            bearer(AUTH_LLAVE) {
                authenticate { credencial -> if (credencial.token == llave) UserIdPrincipal("app") else null }
            }
        }
    }

    rutas(repositorio, protegidas = config.llaveApi != null)
    log.info("API lista en el puerto ${config.puerto} (datos de demo: ${config.datosDemo}, llave: ${config.llaveApi != null})")
}
