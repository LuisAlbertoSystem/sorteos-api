-- La Yapa: posiciones extra del mismo sorteo verificable (después de los suplentes), que el
-- anfitrión revela al final de la transmisión. Cofre: un nombre de premio por puesto.
ALTER TABLE sorteos ADD COLUMN yapas INTEGER NOT NULL DEFAULT 0;
ALTER TABLE sorteos ADD COLUMN yapa_revelada BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE sorteos ADD COLUMN premio_yapa VARCHAR(200);
ALTER TABLE sorteos ADD COLUMN premios_puestos TEXT;
