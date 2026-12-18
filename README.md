# API de muestras

API REST en **Kotlin con Ktor** para registrar y consultar muestras de laboratorio. Es el servidor del ecosistema de demos:

```mermaid
flowchart LR
    E[Etiquetas de muestra<br/>imprime y exporta CSV] -->|POST /muestras/csv| API[API de muestras<br/>Ktor]
    S[Escáner de muestras<br/>lee el QR] -->|GET y PATCH /muestras/folio| API
    P[Panel de muestras<br/>Flutter] -->|GET /muestras y /estadisticas| API
    API --> DB[(SQL Server o H2)]
```

## Qué demuestra

- **Ktor 3** con ContentNegotiation (kotlinx.serialization), StatusPages, CORS y CallLogging.
- **Exposed + HikariCP** contra **SQL Server**, o **H2 en memoria** para la demo sin instalar nada.
- **Carga masiva** en JSON o con el mismo **CSV** que exporta la app de etiquetas (comillas, BOM de Excel y saltos de línea de Windows).
- **Autenticación opcional** con llave (`Authorization: Bearer …`).
- **Errores claros** en JSON: 400 con lo que está mal, 404 si el folio no existe.
- **Pruebas de integración** con `testApplication` y una base H2 nueva por prueba.
- **Docker Compose** con SQL Server Express.

## Endpoints

| Método | Ruta | Qué hace |
| --- | --- | --- |
| GET | `/salud` | Estado de la API y motor de base de datos (siempre público) |
| GET | `/muestras?buscar=&estado=&limite=` | Lista, de la más reciente a la más vieja |
| GET | `/muestras/{folio}` | Una muestra |
| POST | `/muestras` | Inserta o actualiza una lista de muestras en JSON |
| POST | `/muestras/csv` | Lo mismo, con el CSV de la app de etiquetas |
| PATCH | `/muestras/{folio}/estado` | Cambia a `REGISTRADA`, `EN_ANALISIS` o `CONCLUIDA` |
| GET | `/estadisticas?dias=14` | Total, conteo por estado y muestras por día |

Ejemplo de muestra:

```json
{
  "folio": "M-2026-00042",
  "tipoMuestra": "Agua residual",
  "origen": "Planta norte",
  "analista": "A. Martínez",
  "fecha": "2026-12-18T09:30:00",
  "copias": 1,
  "estado": "REGISTRADA"
}
```

## Cómo correrla

**Demo, sin base de datos** (H2 en memoria con 36 muestras de ejemplo):

```bash
./gradlew run
curl http://localhost:8080/muestras?limite=5
```

**Con SQL Server en Docker:**

```bash
cp .env.example .env    # y cambia la clave
docker compose up --build
```

**Con tu propio SQL Server**, define estas variables de entorno antes de `./gradlew run`:

| Variable | Ejemplo |
| --- | --- |
| `DB_URL` | `jdbc:sqlserver://localhost\SQLEXPRESS;databaseName=MUESTRAS;encrypt=true;trustServerCertificate=true` |
| `DB_USUARIO` / `DB_CLAVE` | usuario de SQL Server |
| `API_LLAVE` | cualquier texto largo; si no la defines, la API no pide llave |
| `DEMO` | `true` para cargar datos de ejemplo |
| `PUERTO` | `8080` |

El script `sql/crear_base.sql` crea la base, la tabla y los índices.

**Subir el CSV de la app de etiquetas:**

```bash
curl -X POST http://localhost:8080/muestras/csv -H "Content-Type: text/csv" --data-binary @etiquetas_2026-12-18.csv
```

## Pruebas

```bash
./gradlew test
```

## Licencia

[MIT](LICENSE)
