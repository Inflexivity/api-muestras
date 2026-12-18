package com.inflexivity.muestras

/**
 * Lee el CSV que exporta la app de etiquetas:
 * folio,tipo_muestra,origen,analista,fecha,copias
 * Acepta comillas (RFC 4180), la marca BOM de Excel y saltos de línea de Windows.
 */
object LectorCsv {
    private val ENCABEZADOS = listOf("folio", "tipo_muestra", "origen", "analista", "fecha", "copias")

    fun leer(texto: String): List<NuevaMuestra> {
        val filas = filas(texto.removePrefix("\uFEFF")).filter { fila -> fila.any { it.isNotBlank() } }
        if (filas.isEmpty()) return emptyList()

        val encabezado = filas.first().map { it.trim().lowercase() }
        val faltan = listOf("folio", "tipo_muestra", "fecha").filter { it !in encabezado }
        if (faltan.isNotEmpty()) {
            throw SolicitudInvalida("Al CSV le faltan las columnas: ${faltan.joinToString()}. Se esperan: ${ENCABEZADOS.joinToString(",")}")
        }
        val col = encabezado.withIndex().associate { (i, nombre) -> nombre to i }

        return filas.drop(1).mapIndexed { i, fila ->
            fun valor(nombre: String) = col[nombre]?.let { fila.getOrNull(it) }?.trim().orEmpty()
            NuevaMuestra(
                folio = valor("folio"),
                tipoMuestra = valor("tipo_muestra"),
                origen = valor("origen"),
                analista = valor("analista"),
                fecha = valor("fecha"),
                copias = valor("copias").ifEmpty { "1" }.toIntOrNull()
                    ?: throw SolicitudInvalida("Copias inválidas en la fila ${i + 2}"),
            )
        }
    }

    /** Separa en filas y celdas respetando comillas, comas y saltos de línea dentro de comillas. */
    fun filas(texto: String): List<List<String>> {
        val filas = mutableListOf<List<String>>()
        var fila = mutableListOf<String>()
        val celda = StringBuilder()
        var entreComillas = false
        var i = 0
        while (i < texto.length) {
            val c = texto[i]
            when {
                entreComillas && c == '"' && texto.getOrNull(i + 1) == '"' -> { celda.append('"'); i++ }
                c == '"' -> entreComillas = !entreComillas
                !entreComillas && c == ',' -> { fila.add(celda.toString()); celda.clear() }
                !entreComillas && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && texto.getOrNull(i + 1) == '\n') i++
                    fila.add(celda.toString()); celda.clear()
                    filas.add(fila); fila = mutableListOf()
                }
                else -> celda.append(c)
            }
            i++
        }
        if (celda.isNotEmpty() || fila.isNotEmpty()) {
            fila.add(celda.toString())
            filas.add(fila)
        }
        return filas
    }
}
