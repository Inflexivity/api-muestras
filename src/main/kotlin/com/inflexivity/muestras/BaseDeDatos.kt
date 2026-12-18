package com.inflexivity.muestras

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import kotlinx.coroutines.Dispatchers
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.like
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.javatime.datetime
import org.jetbrains.exposed.sql.lowerCase
import org.jetbrains.exposed.sql.or
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.time.LocalDate
import java.time.LocalDateTime

object TablaMuestras : Table("muestras") {
    val folio = varchar("folio", Reglas.MAX_FOLIO)
    val tipoMuestra = varchar("tipo_muestra", Reglas.MAX_TEXTO)
    val origen = varchar("origen", Reglas.MAX_TEXTO)
    val analista = varchar("analista", Reglas.MAX_TEXTO)
    val fecha = datetime("fecha")
    val copias = integer("copias")
    val estado = varchar("estado", 20)
    val actualizadaEn = datetime("actualizada_en")

    override val primaryKey = PrimaryKey(folio)
}

fun conectar(config: Configuracion): Database {
    val fuente = HikariDataSource(
        HikariConfig().apply {
            jdbcUrl = config.urlBaseDeDatos
            config.usuarioBaseDeDatos?.let { username = it }
            config.claveBaseDeDatos?.let { password = it }
            maximumPoolSize = 5
        },
    )
    val db = Database.connect(fuente)
    transaction(db) { SchemaUtils.create(TablaMuestras) }
    return db
}

class RepositorioMuestras(private val db: Database) {

    private suspend fun <T> consulta(bloque: suspend () -> T): T =
        newSuspendedTransaction(Dispatchers.IO, db) { bloque() }

    suspend fun listar(buscar: String?, estado: EstadoMuestra?, limite: Int): List<Muestra> = consulta {
        val texto = buscar?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        TablaMuestras.selectAll()
            .where {
                val filtroTexto = texto?.let {
                    (TablaMuestras.folio.lowerCase() like "%$it%") or
                        (TablaMuestras.tipoMuestra.lowerCase() like "%$it%") or
                        (TablaMuestras.origen.lowerCase() like "%$it%")
                }
                val filtroEstado = estado?.let { TablaMuestras.estado eq it.name }
                listOfNotNull(filtroTexto, filtroEstado).reduceOrNull { a, b -> a and b } ?: Op.TRUE
            }
            .orderBy(TablaMuestras.fecha, SortOrder.DESC)
            .limit(limite)
            .map { it.aMuestra() }
    }

    suspend fun buscar(folio: String): Muestra? = consulta {
        TablaMuestras.selectAll().where { TablaMuestras.folio eq folio }.singleOrNull()?.aMuestra()
    }

    /** Inserta las nuevas y actualiza las que ya existían (por folio), todo en una transacción. */
    suspend fun guardar(muestras: List<NuevaMuestra>): ResultadoCarga = consulta {
        var insertadas = 0
        var actualizadas = 0
        val ahora = LocalDateTime.now()
        for (m in muestras) {
            val fecha = Reglas.leerFecha(m.fecha)
            val cambiadas = TablaMuestras.update({ TablaMuestras.folio eq m.folio }) {
                it[tipoMuestra] = m.tipoMuestra
                it[origen] = m.origen
                it[analista] = m.analista
                it[TablaMuestras.fecha] = fecha
                it[copias] = m.copias
                it[actualizadaEn] = ahora
            }
            if (cambiadas > 0) {
                actualizadas++
            } else {
                TablaMuestras.insert {
                    it[folio] = m.folio
                    it[tipoMuestra] = m.tipoMuestra
                    it[origen] = m.origen
                    it[analista] = m.analista
                    it[TablaMuestras.fecha] = fecha
                    it[copias] = m.copias
                    it[estado] = EstadoMuestra.REGISTRADA.name
                    it[actualizadaEn] = ahora
                }
                insertadas++
            }
        }
        ResultadoCarga(insertadas, actualizadas)
    }

    suspend fun cambiarEstado(folio: String, nuevo: EstadoMuestra): Muestra = consulta {
        val cambiadas = TablaMuestras.update({ TablaMuestras.folio eq folio }) {
            it[estado] = nuevo.name
            it[actualizadaEn] = LocalDateTime.now()
        }
        if (cambiadas == 0) throw NoEncontrada("No existe la muestra $folio")
        TablaMuestras.selectAll().where { TablaMuestras.folio eq folio }.single().aMuestra()
    }

    suspend fun estadisticas(dias: Int, hoy: LocalDate = LocalDate.now()): Estadisticas = consulta {
        val todas = TablaMuestras.selectAll().map { it.aMuestra() }
        val desde = hoy.minusDays(dias - 1L)
        val porDia = todas.groupingBy { it.fecha.take(10) }.eachCount()
        Estadisticas(
            total = todas.size,
            porEstado = EstadoMuestra.entries.associateWith { e -> todas.count { it.estado == e } },
            ultimosDias = (0 until dias).map { desde.plusDays(it.toLong()).toString() }
                .map { dia -> MuestrasPorDia(dia, porDia[dia] ?: 0) },
        )
    }

    suspend fun nombreMotor(): String = consulta { db.vendor }

    private fun ResultRow.aMuestra() = Muestra(
        folio = this[TablaMuestras.folio],
        tipoMuestra = this[TablaMuestras.tipoMuestra],
        origen = this[TablaMuestras.origen],
        analista = this[TablaMuestras.analista],
        fecha = Reglas.escribirFecha(this[TablaMuestras.fecha]),
        copias = this[TablaMuestras.copias],
        estado = EstadoMuestra.valueOf(this[TablaMuestras.estado]),
    )
}

/** Datos de ejemplo para que la demo tenga algo que mostrar al arrancar. */
suspend fun RepositorioMuestras.sembrarDemo(hoy: LocalDateTime = LocalDateTime.now()) {
    if (listar(null, null, 1).isNotEmpty()) return
    val tipos = listOf("Agua residual", "Agua potable", "Suelo", "Lodo", "Aceite usado", "Polvo de fundición")
    val origenes = listOf("Planta norte", "Planta sur", "Pozo 3", "Cliente externo", "Almacén")
    val analistas = listOf("A. Martínez", "L. Pérez", "R. Gómez")
    val muestras = (1..36).map { n ->
        val fecha = hoy.minusHours(n * 6L + (n % 5))
        NuevaMuestra(
            folio = "M-${fecha.year}-${(1000 - n).toString().padStart(5, '0')}",
            tipoMuestra = tipos[n % tipos.size],
            origen = origenes[n % origenes.size],
            analista = analistas[n % analistas.size],
            fecha = Reglas.escribirFecha(fecha),
        )
    }
    guardar(muestras)
    // Las más viejas ya avanzaron en el laboratorio.
    muestras.drop(8).forEachIndexed { i, m ->
        cambiarEstado(m.folio, if (i % 3 == 0) EstadoMuestra.EN_ANALISIS else EstadoMuestra.CONCLUIDA)
    }
}
