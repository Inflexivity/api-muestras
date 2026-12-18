package com.inflexivity.muestras

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing

private const val LIMITE_MAXIMO = 500

fun Application.rutas(repositorio: RepositorioMuestras, protegidas: Boolean) {
    routing {
        get("/salud") {
            call.respond(Salud("ok", repositorio.nombreMotor()))
        }
        if (protegidas) {
            authenticate(AUTH_LLAVE) { rutasMuestras(repositorio) }
        } else {
            rutasMuestras(repositorio)
        }
    }
}

private fun Route.rutasMuestras(repositorio: RepositorioMuestras) {
    route("/muestras") {
        // GET /muestras?buscar=agua&estado=EN_ANALISIS&limite=50
        get {
            val parametros = call.request.queryParameters
            val estado = parametros["estado"]?.let { texto ->
                EstadoMuestra.entries.firstOrNull { it.name == texto.uppercase() }
                    ?: throw SolicitudInvalida("Estado desconocido: $texto. Usa ${EstadoMuestra.entries.joinToString()}")
            }
            val limite = (parametros["limite"]?.toIntOrNull() ?: 100).coerceIn(1, LIMITE_MAXIMO)
            call.respond(repositorio.listar(parametros["buscar"], estado, limite))
        }

        get("/{folio}") {
            val folio = call.parameters["folio"]!!
            call.respond(repositorio.buscar(folio) ?: throw NoEncontrada("No existe la muestra $folio"))
        }

        // Carga desde la app de etiquetas: una lista en JSON.
        post {
            val muestras = call.receive<List<NuevaMuestra>>().map(Reglas::validar)
            if (muestras.isEmpty()) throw SolicitudInvalida("La lista está vacía")
            call.respond(HttpStatusCode.OK, repositorio.guardar(muestras))
        }

        // El mismo CSV que exporta la app de etiquetas, tal cual.
        post("/csv") {
            val muestras = LectorCsv.leer(call.receiveText()).map(Reglas::validar)
            if (muestras.isEmpty()) throw SolicitudInvalida("El CSV no tiene filas")
            call.respond(HttpStatusCode.OK, repositorio.guardar(muestras))
        }

        patch("/{folio}/estado") {
            val folio = call.parameters["folio"]!!
            val cambio = call.receive<CambioEstado>()
            call.respond(repositorio.cambiarEstado(folio, cambio.estado))
        }
    }

    // GET /estadisticas?dias=14
    get("/estadisticas") {
        val dias = (call.request.queryParameters["dias"]?.toIntOrNull() ?: 14).coerceIn(1, 90)
        call.respond(repositorio.estadisticas(dias))
    }
}
