package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.ConfirmarRecuperacionDTO;
import com.lecherazo.sorteosapi.dto.CuentaUpdateDTO;
import com.lecherazo.sorteosapi.dto.UsuarioActualizarDTO;
import com.lecherazo.sorteosapi.dto.UsuarioCreateDTO;
import com.lecherazo.sorteosapi.dto.UsuarioDTO;
import com.lecherazo.sorteosapi.exception.Conflicto;
import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.DevolucionRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

@Service
public class UsuarioService {

    private static final int MAX_INTENTOS_CODIGO = 5;
    private static final int MAX_BYTES_PASSWORD = 72; // límite de bcrypt

    private final UsuarioRepository usuarioRepository;
    private final BoletoRepository boletoRepository;
    private final DevolucionRepository devolucionRepository;
    private final SorteoRepository sorteoRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final AuditoriaService auditoriaService;
    private final Clock reloj;
    private final SecureRandom random = new SecureRandom();

    public UsuarioService(UsuarioRepository usuarioRepository, BoletoRepository boletoRepository,
                          DevolucionRepository devolucionRepository, SorteoRepository sorteoRepository,
                          PasswordEncoder passwordEncoder, EmailService emailService,
                          AuditoriaService auditoriaService, Clock reloj) {
        this.usuarioRepository = usuarioRepository;
        this.boletoRepository = boletoRepository;
        this.devolucionRepository = devolucionRepository;
        this.sorteoRepository = sorteoRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.auditoriaService = auditoriaService;
        this.reloj = reloj;
    }

    public static String normalizarCorreo(String correo) {
        return correo == null ? null : correo.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public List<UsuarioDTO> listarTodos() {
        return usuarioRepository.findAll().stream().map(UsuarioDTO::fromEntity).toList();
    }

    @Transactional(readOnly = true)
    public UsuarioDTO buscarPorId(Long id) {
        return UsuarioDTO.fromEntity(buscarEntidad(id));
    }

    @Transactional(readOnly = true)
    public UsuarioDTO miCuenta(String correo) {
        return UsuarioDTO.fromEntity(buscarPorCorreo(correo));
    }

    @Transactional
    public UsuarioDTO actualizarMiCuenta(String correo, CuentaUpdateDTO dto) {
        Usuario usuario = buscarPorCorreo(correo);
        usuario.setNombre(dto.getNombre().trim());
        usuario.setTelefono(limpiarTelefono(dto.getTelefono()));
        return UsuarioDTO.fromEntity(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioDTO crear(UsuarioCreateDTO dto) {
        if (!Boolean.TRUE.equals(dto.getAceptaTerminos())) {
            throw new ReglaNegocio("Debes aceptar las bases y confirmar que eres mayor de 18 años");
        }
        validarLargoPassword(dto.getPassword());
        String correo = normalizarCorreo(dto.getCorreo());
        if (usuarioRepository.existsByCorreoIgnoreCase(correo)) {
            throw new Conflicto("Ya existe una cuenta registrada con este correo");
        }

        Usuario usuario = new Usuario();
        usuario.setNombre(dto.getNombre().trim());
        usuario.setCorreo(correo);
        usuario.setTelefono(limpiarTelefono(dto.getTelefono()));
        usuario.setPassword(passwordEncoder.encode(dto.getPassword()));
        usuario.setRol(Usuario.Rol.CLIENTE);
        usuario.setTerminosAceptadosEn(LocalDateTime.now(reloj));
        return UsuarioDTO.fromEntity(usuarioRepository.save(usuario));
    }

    @Transactional
    public UsuarioDTO actualizar(Long id, UsuarioActualizarDTO dto, String correoAdmin) {
        Usuario usuario = buscarEntidad(id);
        String correo = normalizarCorreo(dto.getCorreo());
        if (usuarioRepository.existsByCorreoIgnoreCaseAndIdNot(correo, id)) {
            throw new Conflicto("Ya existe una cuenta registrada con este correo");
        }
        boolean cambioCorreo = !correo.equals(usuario.getCorreo());
        usuario.setNombre(dto.getNombre().trim());
        usuario.setCorreo(correo);
        usuario.setTelefono(limpiarTelefono(dto.getTelefono()));
        if (cambioCorreo) {
            // Los tokens llevan el correo anterior: dejan de servir
            usuario.setTokenVersion(usuario.getTokenVersion() + 1);
        }
        Usuario guardado = usuarioRepository.save(usuario);
        auditoriaService.registrar(correoAdmin, "USUARIO_EDITADO", "usuario " + id + " (" + correo + ")");
        return UsuarioDTO.fromEntity(guardado);
    }

    @Transactional
    public void eliminar(Long id, String correoAdmin) {
        Usuario usuario = buscarEntidad(id);
        if (boletoRepository.existsByUsuarioId(id)) {
            throw new Conflicto("Este usuario tiene boletos registrados y no se puede eliminar");
        }
        if (devolucionRepository.existsByUsuarioId(id)) {
            throw new Conflicto("Este usuario tiene devoluciones registradas y no se puede eliminar");
        }
        if (sorteoRepository.existsByGanadorId(id)) {
            throw new Conflicto("Este usuario ganó un sorteo y no se puede eliminar");
        }
        usuarioRepository.delete(usuario);
        auditoriaService.registrar(correoAdmin, "USUARIO_ELIMINADO", "usuario " + id + " (" + usuario.getCorreo() + ")");
    }

    /** Responde igual exista o no el correo, para no revelar qué cuentas existen. */
    @Transactional
    public void solicitarRecuperacion(String correo) {
        usuarioRepository.buscarPorCorreoConBloqueo(normalizarCorreo(correo)).ifPresent(usuario -> {
            String codigo = String.format("%06d", random.nextInt(1_000_000));
            usuario.setCodigoRecuperacion(codigo);
            usuario.setCodigoRecuperacionExpira(LocalDateTime.now(reloj).plusMinutes(15));
            usuario.setIntentosRecuperacion(0);
            usuarioRepository.save(usuario);

            String cuerpo = "Tu código para recuperar tu contraseña es: " + codigo +
                    "\n\nEste código vence en 15 minutos. Si no lo solicitaste, ignora este correo.";
            emailService.enviar(usuario.getCorreo(), "Recupera tu contraseña - Lecherazos", cuerpo);
        });
    }

    @Transactional
    public void cambiarPassword(String correo, String actual, String nueva) {
        Usuario usuario = buscarPorCorreo(correo);
        if (!passwordEncoder.matches(actual, usuario.getPassword())) {
            throw new ReglaNegocio("La contraseña actual no es correcta");
        }
        validarLargoPassword(nueva);
        usuario.setPassword(passwordEncoder.encode(nueva));
        usuario.setTokenVersion(usuario.getTokenVersion() + 1);
        usuarioRepository.save(usuario);
        auditoriaService.registrar(usuario.getCorreo(), "PASSWORD_CAMBIADA", "cambio de contraseña desde la cuenta");
    }

    /**
     * Los intentos fallidos deben guardarse aunque se lance el error: por eso las excepciones de
     * negocio no deshacen la transacción. La fila del usuario se bloquea para que contar intentos
     * sea atómico aunque lleguen peticiones a la vez.
     */
    @Transactional(noRollbackFor = {Conflicto.class, ReglaNegocio.class})
    public void confirmarRecuperacion(ConfirmarRecuperacionDTO dto) {
        Usuario usuario = usuarioRepository.buscarPorCorreoConBloqueo(normalizarCorreo(dto.getCorreo()))
                .orElseThrow(() -> new ReglaNegocio("El código no es válido"));

        if (usuario.getCodigoRecuperacion() == null || usuario.getCodigoRecuperacionExpira() == null) {
            throw new ReglaNegocio("El código no es válido");
        }

        if (usuario.getCodigoRecuperacionExpira().isBefore(LocalDateTime.now(reloj))) {
            usuario.setCodigoRecuperacion(null);
            usuario.setCodigoRecuperacionExpira(null);
            usuarioRepository.save(usuario);
            throw new ReglaNegocio("El código ha expirado, solicita uno nuevo");
        }

        boolean coincide = MessageDigest.isEqual(
                usuario.getCodigoRecuperacion().getBytes(StandardCharsets.UTF_8),
                dto.getCodigo().getBytes(StandardCharsets.UTF_8));
        if (!coincide) {
            int intentos = (usuario.getIntentosRecuperacion() == null ? 0 : usuario.getIntentosRecuperacion()) + 1;
            if (intentos >= MAX_INTENTOS_CODIGO) {
                usuario.setCodigoRecuperacion(null);
                usuario.setCodigoRecuperacionExpira(null);
                usuario.setIntentosRecuperacion(0);
                usuarioRepository.save(usuario);
                throw new ReglaNegocio("Demasiados intentos. Solicita un nuevo código");
            }
            usuario.setIntentosRecuperacion(intentos);
            usuarioRepository.save(usuario);
            throw new ReglaNegocio("El código no es válido");
        }

        validarLargoPassword(dto.getNuevaPassword());
        usuario.setPassword(passwordEncoder.encode(dto.getNuevaPassword()));
        usuario.setCodigoRecuperacion(null);
        usuario.setCodigoRecuperacionExpira(null);
        usuario.setIntentosRecuperacion(0);
        usuario.setTokenVersion(usuario.getTokenVersion() + 1);
        usuarioRepository.save(usuario);
        auditoriaService.registrar(usuario.getCorreo(), "PASSWORD_RECUPERADA", "recuperación con código");
    }

    private Usuario buscarEntidad(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new NoEncontrado("Usuario no encontrado con id " + id));
    }

    private Usuario buscarPorCorreo(String correo) {
        return usuarioRepository.findByCorreoIgnoreCase(correo)
                .orElseThrow(() -> new NoEncontrado("Usuario no encontrado"));
    }

    private void validarLargoPassword(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES_PASSWORD) {
            throw new ReglaNegocio("La contraseña es demasiado larga (máximo 72 bytes)");
        }
    }

    private String limpiarTelefono(String telefono) {
        return telefono == null || telefono.isBlank() ? null : telefono.trim();
    }
}
