package com.inflexivity.muestras

import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

enum class EstadoMuestra { REGISTRADA, EN_ANALISIS, CONCLUIDA }

/** Lo que devuelve la API. La fecha va en ISO 8601 local: 2026-12-18T09:30:00. */
@Serializable
data class Muestra(
    val folio: String,
    val tipoMuestra: String,
    val origen: String = "",
    val analista: String = "",
    val fecha: String,
    val copias: Int = 1,
    val estado: EstadoMuestra = EstadoMuestra.REGISTRADA,
)

/** Lo que manda la app de etiquetas al imprimir. */
@Serializable
data class NuevaMuestra(
    val folio: String,
    val tipoMuestra: String,
    val origen: String = "",
    val analista: String = "",
    val fecha: String,
    val copias: Int = 1,
)

@Serializable
data class CambioEstado(val estado: EstadoMuestra)

@Serializable
data class ResultadoCarga(val insertadas: Int, val actualizadas: Int)

@Serializable
data class MuestrasPorDia(val dia: String, val total: Int)

@Serializable
data class Estadisticas(
    val total: Int,
    val porEstado: Map<EstadoMuestra, Int>,
    val ultimosDias: List<MuestrasPorDia>,
)

@Serializable
data class Salud(val estado: String, val baseDeDatos: String)

@Serializable
data class ErrorApi(val error: String)

class SolicitudInvalida(mensaje: String) : RuntimeException(mensaje)
class NoEncontrada(mensaje: String) : RuntimeException(mensaje)

object Reglas {
    const val MAX_FOLIO = 40
    const val MAX_TEXTO = 120
    private val formatos = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE_TIME,
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"), // el formato del CSV de la app de etiquetas
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
    )

    fun leerFecha(texto: String): LocalDateTime {
        for (formato in formatos) {
            try {
                return LocalDateTime.parse(texto.trim(), formato)
            } catch (_: DateTimeParseException) {
                // probar el siguiente
            }
        }
        throw SolicitudInvalida("Fecha inválida: \"$texto\". Usa 2026-12-18T09:30:00 o 2026-12-18 09:30")
    }

    fun escribirFecha(fecha: LocalDateTime): String = fecha.withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    /** Revisa una muestra y la devuelve limpia, o explica qué está mal. */
    fun validar(m: NuevaMuestra): NuevaMuestra {
        val folio = m.folio.trim()
        if (folio.isEmpty()) throw SolicitudInvalida("El folio es obligatorio")
        if (folio.length > MAX_FOLIO) throw SolicitudInvalida("El folio $folio pasa de $MAX_FOLIO caracteres")
        if (m.tipoMuestra.isBlank()) throw SolicitudInvalida("Falta el tipo de muestra en $folio")
        if (m.copias !in 1..50) throw SolicitudInvalida("Las copias de $folio deben estar entre 1 y 50")
        leerFecha(m.fecha)
        return m.copy(
            folio = folio,
            tipoMuestra = m.tipoMuestra.trim().take(MAX_TEXTO),
            origen = m.origen.trim().take(MAX_TEXTO),
            analista = m.analista.trim().take(MAX_TEXTO),
        )
    }
}
