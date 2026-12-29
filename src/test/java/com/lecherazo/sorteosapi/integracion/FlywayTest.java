package com.lecherazo.sorteosapi.integracion;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Flyway sobre base vacía, V1 idempotente y adopción de una base creada antes por Hibernate. */
@SpringBootTest
@ActiveProfiles("test")
class FlywayTest {

    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;

    private String leer(String ruta) throws Exception {
        return new String(new ClassPathResource(ruta).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private void ejecutar(Connection c, String script) throws Exception {
        try (Statement st = c.createStatement()) {
            st.execute(script); // el driver de PostgreSQL entiende varios comandos y bloques DO $$
        }
    }

    @Test
    void flywayAplicoV1SobreLaBaseVacia() {
        List<String> versiones = jdbc.queryForList("SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);
        assertTrue(versiones.contains("1"), "V1 aplicada: " + versiones);
        for (String tabla : List.of("usuarios", "sorteos", "boletos", "configuracion_pago", "devoluciones", "auditoria")) {
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_name = ? AND table_schema = current_schema()", Integer.class, tabla), tabla);
        }
        for (String indice : List.of("uq_boletos_sorteo_numero", "idx_boletos_sorteo_estado", "idx_boletos_codigo_pago", "uq_usuarios_correo_lower")) {
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM pg_indexes WHERE indexname = ? AND schemaname = current_schema()", Integer.class, indice), indice);
        }
    }

    @Test
    void v1EsIdempotenteSobreLaMismaBase() throws Exception {
        String v1 = leer("db/migration/V1__esquema.sql");
        try (Connection c = dataSource.getConnection()) {
            ejecutar(c, v1);
            ejecutar(c, v1);
        }
        assertTrue(jdbc.queryForObject("SELECT count(*) FROM sorteos", Integer.class) >= 0);
    }

    @Test
    void v1CreaTodoSobreUnEsquemaVacioYHibernateLoValida() throws Exception {
        String v1 = leer("db/migration/V1__esquema.sql");
        try (Connection c = dataSource.getConnection()) {
            ejecutar(c, "DROP SCHEMA IF EXISTS vacio CASCADE; CREATE SCHEMA vacio; SET search_path TO vacio");
            try {
                ejecutar(c, v1);
                try (var rs = c.createStatement().executeQuery("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'vacio'")) {
                    assertTrue(rs.next());
                    assertEquals(6, rs.getInt(1));
                }
                ejecutar(c, "INSERT INTO usuarios (nombre, correo, password, rol) VALUES ('A', 'a@x.com', 'x', 'CLIENTE')");
                assertThrows(Exception.class, () -> ejecutar(c, "INSERT INTO usuarios (nombre, correo, password) VALUES ('B', 'A@X.com', 'x')"));
            } finally {
                ejecutar(c, "SET search_path TO public; DROP SCHEMA IF EXISTS vacio CASCADE");
            }
        }
    }

    @Test
    void v1AdoptaUnaBaseCreadaPorHibernateSinPerderDatos() throws Exception {
        String legado = leer("legacy-schema.sql");
        String v1 = leer("db/migration/V1__esquema.sql");
        try (Connection c = dataSource.getConnection()) {
            c.setAutoCommit(true);
            ejecutar(c, "DROP SCHEMA IF EXISTS legado CASCADE; CREATE SCHEMA legado; SET search_path TO legado");
            try {
                ejecutar(c, legado);
                // datos que ya existían antes de v2
                ejecutar(c, "INSERT INTO usuarios (nombre, correo, password, rol) VALUES ('Vieja', 'vieja@test.com', 'x', 'CLIENTE');"
                        + "INSERT INTO sorteos (titulo, total_numeros, precio_por_numero, estado) VALUES ('Antiguo', 2, 5, 'ACTIVO');"
                        + "INSERT INTO sorteos (titulo, total_numeros, precio_por_numero, estado) VALUES ('Terminado', 1, 5, 'FINALIZADO');"
                        + "INSERT INTO boletos (numero, estado, sorteo_id) VALUES (0, 'DISPONIBLE', 1), (1, 'DISPONIBLE', 1);");
                ejecutar(c, v1);
                ejecutar(c, v1); // y otra vez
                // los datos siguen
                try (var rs = c.createStatement().executeQuery("SELECT max_por_persona, metodo FROM sorteos ORDER BY id")) {
                    assertTrue(rs.next());
                    assertEquals(10, rs.getInt(1));
                    assertEquals("VERIFICABLE", rs.getString(2));
                    assertTrue(rs.next());
                    assertEquals("MANUAL", rs.getString(2), "los finalizados antes de v2 fueron manuales");
                }
                // ahora admite el estado CERRADO (el CHECK viejo de Hibernate se reemplazó)
                ejecutar(c, "UPDATE sorteos SET estado = 'CERRADO' WHERE id = 1");
                // y ya no admite números repetidos en un sorteo
                assertThrows(Exception.class, () -> ejecutar(c, "INSERT INTO boletos (numero, estado, sorteo_id) VALUES (1, 'DISPONIBLE', 1)"));
                // ni correos que solo difieren en mayúsculas
                assertThrows(Exception.class, () -> ejecutar(c, "INSERT INTO usuarios (nombre, correo, password) VALUES ('X', 'VIEJA@test.com', 'x')"));
            } finally {
                ejecutar(c, "SET search_path TO public; DROP SCHEMA IF EXISTS legado CASCADE");
            }
        }
    }
}
