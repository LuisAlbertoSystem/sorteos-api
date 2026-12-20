package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.ConfirmarRecuperacionDTO;
import com.lecherazo.sorteosapi.dto.UsuarioCreateDTO;
import com.lecherazo.sorteosapi.dto.UsuarioDTO;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class UsuarioService {

    private static final int MAX_INTENTOS_CODIGO = 5;

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SecureRandom random = new SecureRandom();

    public UsuarioService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder, EmailService emailService) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    public List<UsuarioDTO> listarTodos() {
        return usuarioRepository.findAll().stream().map(UsuarioDTO::fromEntity).toList();
    }

    public UsuarioDTO buscarPorId(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado con id " + id));
        return UsuarioDTO.fromEntity(usuario);
    }

    public UsuarioDTO crear(UsuarioCreateDTO dto) {
        if (usuarioRepository.findByCorreo(dto.getCorreo()).isPresent()) {
            throw new RuntimeException("Ya existe una cuenta registrada con este correo");
        }

        Usuario usuario = new Usuario();
        usuario.setNombre(dto.getNombre());
        usuario.setCorreo(dto.getCorreo());
        usuario.setTelefono(dto.getTelefono());
        usuario.setPassword(passwordEncoder.encode(dto.getPassword()));
        usuario.setRol(Usuario.Rol.CLIENTE);
        return UsuarioDTO.fromEntity(usuarioRepository.save(usuario));
    }

    public UsuarioDTO actualizar(Long id, UsuarioCreateDTO dto) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado con id " + id));

        usuario.setNombre(dto.getNombre());
        usuario.setCorreo(dto.getCorreo());
        usuario.setTelefono(dto.getTelefono());
        return UsuarioDTO.fromEntity(usuarioRepository.save(usuario));
    }

    @Transactional
    public void eliminar(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado con id " + id));
        if (usuario.getBoletos() != null && !usuario.getBoletos().isEmpty()) {
            throw new RuntimeException("Este usuario tiene boletos registrados y no se puede eliminar");
        }
        usuarioRepository.delete(usuario);
    }

    /** Responde igual exista o no el correo, para no revelar qué cuentas existen. */
    public void solicitarRecuperacion(String correo) {
        usuarioRepository.findByCorreo(correo).ifPresent(usuario -> {
            String codigo = String.format("%06d", random.nextInt(1_000_000));
            usuario.setCodigoRecuperacion(codigo);
            usuario.setCodigoRecuperacionExpira(LocalDateTime.now().plusMinutes(15));
            usuario.setIntentosRecuperacion(0);
            usuarioRepository.save(usuario);

            String cuerpo = "Tu código para recuperar tu contraseña es: " + codigo +
                    "\n\nEste código vence en 15 minutos. Si no lo solicitaste, ignora este correo.";
            emailService.enviar(usuario.getCorreo(), "Recupera tu contraseña - Lecherazos", cuerpo);
        });
    }

    public void cambiarPassword(String correo, String actual, String nueva) {
        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
        if (!passwordEncoder.matches(actual, usuario.getPassword())) {
            throw new RuntimeException("La contraseña actual no es correcta");
        }
        usuario.setPassword(passwordEncoder.encode(nueva));
        usuarioRepository.save(usuario);
    }

    // Sin @Transactional a propósito: los intentos fallidos deben guardarse aunque luego se lance error.
    public void confirmarRecuperacion(ConfirmarRecuperacionDTO dto) {
        Usuario usuario = usuarioRepository.findByCorreo(dto.getCorreo())
                .orElseThrow(() -> new RuntimeException("El código no es válido"));

        if (usuario.getCodigoRecuperacion() == null || usuario.getCodigoRecuperacionExpira() == null) {
            throw new RuntimeException("El código no es válido");
        }

        if (usuario.getCodigoRecuperacionExpira().isBefore(LocalDateTime.now())) {
            usuario.setCodigoRecuperacion(null);
            usuario.setCodigoRecuperacionExpira(null);
            usuarioRepository.save(usuario);
            throw new RuntimeException("El código ha expirado, solicita uno nuevo");
        }

        if (!usuario.getCodigoRecuperacion().equals(dto.getCodigo())) {
            int intentos = (usuario.getIntentosRecuperacion() == null ? 0 : usuario.getIntentosRecuperacion()) + 1;
            if (intentos >= MAX_INTENTOS_CODIGO) {
                usuario.setCodigoRecuperacion(null);
                usuario.setCodigoRecuperacionExpira(null);
                usuario.setIntentosRecuperacion(0);
                usuarioRepository.save(usuario);
                throw new RuntimeException("Demasiados intentos. Solicita un nuevo código");
            }
            usuario.setIntentosRecuperacion(intentos);
            usuarioRepository.save(usuario);
            throw new RuntimeException("El código no es válido");
        }

        usuario.setPassword(passwordEncoder.encode(dto.getNuevaPassword()));
        usuario.setCodigoRecuperacion(null);
        usuario.setCodigoRecuperacionExpira(null);
        usuario.setIntentosRecuperacion(0);
        usuarioRepository.save(usuario);
    }
}
