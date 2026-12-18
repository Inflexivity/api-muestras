package com.inflexivity.muestras

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class CsvTest {

    @Test
    fun `respeta comillas, comas y comillas dobles`() {
        val filas = LectorCsv.filas("a,\"b, c\",\"d \"\"e\"\"\"\r\n1,2,3")
        assertEquals(listOf(listOf("a", "b, c", "d \"e\""), listOf("1", "2", "3")), filas)
    }

    @Test
    fun `lee las columnas por nombre aunque cambien de orden`() {
        val muestras = LectorCsv.leer("fecha,folio,tipo_muestra\n2026-12-18 10:05,M-1,Suelo\n")
        assertEquals(NuevaMuestra("M-1", "Suelo", fecha = "2026-12-18 10:05"), muestras.single())
    }

    @Test
    fun `avisa si faltan columnas`() {
        val error = assertFailsWith<SolicitudInvalida> { LectorCsv.leer("folio,origen\nM-1,Planta") }
        assertEquals(true, error.message?.contains("tipo_muestra"))
    }

    @Test
    fun `acepta las dos formas de fecha`() {
        assertEquals(Reglas.leerFecha("2026-12-18T09:30:00"), Reglas.leerFecha("2026-12-18 09:30"))
    }
}
