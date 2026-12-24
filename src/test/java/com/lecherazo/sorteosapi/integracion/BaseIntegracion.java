package com.lecherazo.sorteosapi.integracion;

import com.jayway.jsonpath.JsonPath;
import com.lecherazo.sorteosapi.dto.SorteoCreateDTO;
import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import com.lecherazo.sorteosapi.sala.SalaService;
import com.lecherazo.sorteosapi.security.JwtUtil;
import com.lecherazo.sorteosapi.security.LimitadorPeticiones;
import com.lecherazo.sorteosapi.security.LoginLimiter;
import com.lecherazo.sorteosapi.service.SorteoService;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** Base de las pruebas de integración: contexto completo contra PostgreSQL, datos limpios en cada prueba. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ConfiguracionPruebas.class)
public abstract class BaseIntegracion {

    public static final String PASSWORD = "secreta123";

    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected UsuarioRepository usuarios;
    @Autowired protected PasswordEncoder encoder;
    @Autowired protected JwtUtil jwtUtil;
    @Autowired protected SorteoService sorteoService;
    @Autowired protected LimitadorPeticiones limitador;
    @Autowired protected LoginLimiter loginLimiter;
    @Autowired protected FaroSimulado faro;
    @Autowired protected SalaService salaService;
    @Autowired protected com.lecherazo.sorteosapi.envivo.AjustesService ajustesService;

    @BeforeEach
    void limpiarBase() {
        jdbc.execute("TRUNCATE TABLE auditoria, devoluciones, resultados_sorteo, boletos, sorteos, usuarios, configuracion_pago RESTART IDENTITY CASCADE");
        // ajustes es una fila única: se vuelve a sus valores de fábrica en vez de vaciarse
        jdbc.execute("DELETE FROM ajustes");
        jdbc.execute("INSERT INTO ajustes (id) VALUES (1)");
        ajustesService.olvidar();
        limitador.reiniciar();
        loginLimiter.reiniciar();
        faro.caido = false;
        salaService.reiniciar();
    }

    protected Usuario usuario(String correo, Usuario.Rol rol) {
        Usuario u = new Usuario();
        u.setNombre("Ana María Pérez");
        u.setCorreo(correo.toLowerCase());
        u.setTelefono("999111222");
        u.setPassword(encoder.encode(PASSWORD));
        u.setRol(rol);
        return usuarios.save(u);
    }

    protected Usuario cliente(String correo) {
        return usuario(correo, Usuario.Rol.CLIENTE);
    }

    protected Usuario admin() {
        return usuarios.findByCorreoIgnoreCase("admin@test.com").orElseGet(() -> usuario("admin@test.com", Usuario.Rol.ADMIN));
    }

    protected String bearer(Usuario u) {
        Usuario fresco = usuarios.findById(u.getId()).orElseThrow();
        return "Bearer " + jwtUtil.generarToken(fresco.getCorreo(), fresco.getRol().name(), fresco.getTokenVersion());
    }

    protected String tokenAdmin() {
        return bearer(admin());
    }

    /** Crea un sorteo ACTIVO con todos sus números libres. */
    protected SorteoDTO sorteo(int total, String precio, int maxPorPersona) {
        SorteoCreateDTO dto = new SorteoCreateDTO();
        dto.setTitulo("Sorteo de prueba");
        dto.setTotalNumeros(total);
        dto.setPrecioPorNumero(new BigDecimal(precio));
        dto.setMaxPorPersona(maxPorPersona);
        return sorteoService.crear(dto, "admin@test.com");
    }

    /** Crea una sala GRATIS ACTIVA. */
    protected SorteoDTO salaGratis(int total) {
        SorteoCreateDTO dto = new SorteoCreateDTO();
        dto.setTitulo("Sala gratis de prueba");
        dto.setTotalNumeros(total);
        dto.setPrecioPorNumero(BigDecimal.ZERO);
        dto.setMaxPorPersona(1);
        dto.setAcceso("GRATIS");
        return sorteoService.crear(dto, "admin@test.com");
    }

    protected MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder b, String token) {
        return b.header("Authorization", token);
    }

    protected MockHttpServletRequestBuilder postJson(String url, String token, String cuerpo) {
        MockHttpServletRequestBuilder b = post(url).contentType("application/json").content(cuerpo);
        return token == null ? b : b.header("Authorization", token);
    }

    protected static <T> T json(MvcResult r, String ruta) throws Exception {
        return JsonPath.read(r.getResponse().getContentAsString(), ruta);
    }

    /** Reserva n números al azar y devuelve los ids de los boletos. */
    protected java.util.List<Integer> comprar(Usuario u, long sorteoId, int cantidad) throws Exception {
        MvcResult r = mvc.perform(postJson("/api/boletos/comprar/" + sorteoId, bearer(u), "{\"cantidad\":" + cantidad + "}"))
                .andReturn();
        if (r.getResponse().getStatus() != 200) {
            throw new AssertionError("La compra falló: " + r.getResponse().getStatus() + " " + r.getResponse().getContentAsString());
        }
        return json(r, "$.boletos[*].id");
    }
}
