-- Salas gratuitas con alias, código corto para entrar desde la transmisión y ajustes del modo en vivo.

-- PAGADO: el sorteo de siempre (Yape/Plin). GRATIS: se entra con un alias, un número por persona.
ALTER TABLE sorteos ADD COLUMN IF NOT EXISTS acceso varchar(10) NOT NULL DEFAULT 'PAGADO';
-- Código corto (4 a 8 letras y números sin ambigüedades) para escribirlo o escanearlo: /j/K7XM
ALTER TABLE sorteos ADD COLUMN IF NOT EXISTS codigo varchar(8);
UPDATE sorteos SET codigo = upper(substr(md5(id::text || clock_timestamp()::text), 1, 6)) WHERE codigo IS NULL;
ALTER TABLE sorteos ALTER COLUMN codigo SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_sorteos_codigo ON sorteos (codigo);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_sorteos_acceso' AND conrelid = 'sorteos'::regclass) THEN
        ALTER TABLE sorteos ADD CONSTRAINT ck_sorteos_acceso CHECK (acceso IN ('PAGADO', 'GRATIS'));
    END IF;
    -- En una sala gratuita no se cobra nada y cada persona tiene un solo número
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_sorteos_gratis' AND conrelid = 'sorteos'::regclass) THEN
        ALTER TABLE sorteos ADD CONSTRAINT ck_sorteos_gratis CHECK (
            acceso = 'PAGADO' AND precio_por_numero > 0
            OR acceso = 'GRATIS' AND precio_por_numero = 0 AND max_por_persona = 1);
    END IF;
END $$;

-- Invitados: el navegador guarda un identificador al azar; aquí solo su huella, para no duplicar
-- a la misma persona si toca dos veces o pierde su sesión.
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS dispositivo varchar(64);
CREATE INDEX IF NOT EXISTS idx_usuarios_dispositivo ON usuarios (dispositivo);
CREATE INDEX IF NOT EXISTS idx_boletos_sorteo_fecha ON boletos (sorteo_id, fecha_compra DESC);

-- Una sola fila: lo que se ve en la transmisión y los interruptores de cada función.
CREATE TABLE IF NOT EXISTS ajustes (
    id                 integer PRIMARY KEY CHECK (id = 1),
    sorteo_en_antena   bigint REFERENCES sorteos (id) ON DELETE SET NULL,
    qr_visible         boolean NOT NULL DEFAULT true,
    sonido             boolean NOT NULL DEFAULT true,
    voz                boolean NOT NULL DEFAULT true,
    animaciones        boolean NOT NULL DEFAULT true,
    pausa              boolean NOT NULL DEFAULT false,
    emergencia         boolean NOT NULL DEFAULT false,
    mensaje_pausa      varchar(140),
    url_publica        varchar(255),
    tema               varchar(20) NOT NULL DEFAULT 'AUTO',
    tema_hasta         timestamp(6),
    tema_texto         varchar(80),
    repetir_desde_ms   bigint,
    juego_clasico      boolean NOT NULL DEFAULT true,
    juego_lluvia       boolean NOT NULL DEFAULT true,
    salas_gratis       boolean NOT NULL DEFAULT true,
    pagos_automaticos  boolean NOT NULL DEFAULT false,
    experimental       boolean NOT NULL DEFAULT false,
    actualizado        timestamp(6)
);
INSERT INTO ajustes (id) VALUES (1) ON CONFLICT (id) DO NOTHING;
