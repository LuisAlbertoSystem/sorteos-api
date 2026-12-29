package com.lecherazo.sorteosapi.gratis;

import com.lecherazo.sorteosapi.dto.SorteoDTO;
import com.lecherazo.sorteosapi.envivo.AjustesService;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import com.lecherazo.sorteosapi.security.JwtUtil;
import com.lecherazo.sorteosapi.verificable.AlgoritmoLecherazos;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Entrar a una sala gratuita en un toque: con un alias y sin cuenta. Cada persona tiene un número;
 * entrar otra vez (doble toque, recarga, sesión perdida en el mismo navegador) devuelve el mismo.
 */
@Service
public class ParticipacionGratisService {

    /** Dominio que no existe: a estos correos nunca se les escribe. */
    public static final String DOMINIO_INVITADO = "@invitado.lecherazos";
    /** No es un hash válido: ningún invitado puede iniciar sesión con contraseña. */
    static final String SIN_CONTRASENA = "!invitado";
    private static final Pattern DISPOSITIVO = Pattern.compile("[A-Za-z0-9-]{16,64}");

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final UsuarioRepository usuarioRepository;
    private final AjustesService ajustes;
    private final JwtUtil jwt;
    private final Clock reloj;

    public ParticipacionGratisService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                                      UsuarioRepository usuarioRepository, AjustesService ajustes, JwtUtil jwt, Clock reloj) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.usuarioRepository = usuarioRepository;
        this.ajustes = ajustes;
        this.jwt = jwt;
        this.reloj = reloj;
    }

    /** @param correoSesion correo de la sesión actual (cuenta o invitado), o null */
    @Transactional
    public UnirseRespuesta unirse(Long sorteoId, UnirseDTO dto, String correoSesion) {
        if (!ajustes.publico().salasGratis()) {
            throw new Conflicto("Las salas gratuitas están en pausa por un momento");
        }
        sorteoRepository.entradaCompartida(sorteoId);
        Sorteo sorteo = sorteoRepository.findById(sorteoId)
                .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + sorteoId));
        if (sorteo.getAcceso() != Sorteo.Acceso.GRATIS) {
            throw new Conflicto("Esta sala es de pago: elige tus números en la página del sorteo");
        }
        String alias = dto == null || dto.alias() == null || dto.alias().isBlank() ? null : Alias.validar(dto.alias());
        String huella = dto != null && dto.dispositivo() != null && DISPOSITIVO.matcher(dto.dispositivo()).matches()
                ? AlgoritmoLecherazos.sha256Hex(dto.dispositivo().getBytes(StandardCharsets.UTF_8)) : null;

        Usuario usuario = null;
        if (correoSesion != null) {
            usuario = usuarioRepository.buscarPorCorreoConBloqueo(correoSesion).orElse(null);
            // Un invitado que cambia de alias entra como alguien nuevo: los resultados pasados no cambian de nombre
            if (usuario != null && usuario.esInvitado() && alias != null && !alias.equals(usuario.getNombre())) {
                usuario = null;
            }
        }
        if (usuario != null) {
            List<Boleto> ya = boletoRepository.delUsuarioEnSorteo(usuario.getId(), sorteoId);
            if (!ya.isEmpty()) {
                return respuesta(usuario, ya.get(0).getNumero(), sorteoId, false);
            }
        }
        if (sorteo.getEstado() != Sorteo.Estado.ACTIVO) {
            throw new Conflicto("Las inscripciones de esta sala ya cerraron");
        }
        if (usuario == null) {
            if (alias == null) {
                throw new ReglaNegocio("Escribe tu alias para entrar");
            }
            usuario = invitado(alias, huella);
            List<Boleto> ya = boletoRepository.delUsuarioEnSorteo(usuario.getId(), sorteoId);
            if (!ya.isEmpty()) {
                return respuesta(usuario, ya.get(0).getNumero(), sorteoId, false);
            }
        }

        List<Boleto> libre = boletoRepository.elegirDisponiblesAlAzar(sorteoId, 1);
        if (libre.isEmpty()) {
            throw new Conflicto("La sala está llena");
        }
        Boleto b = libre.get(0);
        b.setEstado(Boleto.Estado.VENDIDO);
        b.setUsuario(usuario);
        b.setFechaCompra(LocalDateTime.now(reloj));
        boletoRepository.save(b);
        return respuesta(usuario, b.getNumero(), sorteoId, true);
    }

    /** El mismo navegador con el mismo alias es la misma persona (también si tocó dos veces a la vez). */
    private Usuario invitado(String alias, String huella) {
        if (huella != null) {
            boletoRepository.bloquearCodigo("invitado:" + huella);
            List<Usuario> previos = usuarioRepository.buscarInvitado(huella, alias);
            if (!previos.isEmpty()) {
                return previos.get(0);
            }
        }
        Usuario u = new Usuario();
        u.setNombre(alias);
        u.setCorreo("invitado-" + UUID.randomUUID() + DOMINIO_INVITADO);
        u.setPassword(SIN_CONTRASENA);
        u.setRol(Usuario.Rol.INVITADO);
        u.setDispositivo(huella);
        return usuarioRepository.save(u);
    }

    private UnirseRespuesta respuesta(Usuario u, int numero, long sorteoId, boolean nuevo) {
        String token = jwt.generarToken(u.getCorreo(), u.getRol().name(), u.getTokenVersion());
        return new UnirseRespuesta(token, SorteoDTO.nombrePublico(u), numero, sorteoId, nuevo, u.esInvitado());
    }
}
