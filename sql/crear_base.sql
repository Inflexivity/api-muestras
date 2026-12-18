-- Crea la base y la tabla en SQL Server (Express también sirve).
-- La API crea la tabla sola si no existe; este script es para preparar el servidor a mano
-- o para que un DBA revise el esquema.

IF DB_ID(N'MUESTRAS') IS NULL
    CREATE DATABASE MUESTRAS;
GO

USE MUESTRAS;
GO

IF OBJECT_ID(N'dbo.muestras', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.muestras (
        folio           VARCHAR(40)   NOT NULL PRIMARY KEY,
        tipo_muestra    VARCHAR(120)  NOT NULL,
        origen          VARCHAR(120)  NOT NULL,
        analista        VARCHAR(120)  NOT NULL,
        fecha           DATETIME2(6)  NOT NULL,
        copias          INT           NOT NULL,
        estado          VARCHAR(20)   NOT NULL,
        actualizada_en  DATETIME2(6)  NOT NULL
    );
    CREATE INDEX IX_muestras_fecha ON dbo.muestras (fecha DESC);
    CREATE INDEX IX_muestras_estado ON dbo.muestras (estado);
END
GO

-- Usuario con permisos solo sobre esta base (cambia la contraseña).
-- CREATE LOGIN api_muestras WITH PASSWORD = 'Cambia.Esta.Clave1';
-- CREATE USER api_muestras FOR LOGIN api_muestras;
-- ALTER ROLE db_datareader ADD MEMBER api_muestras;
-- ALTER ROLE db_datawriter ADD MEMBER api_muestras;
