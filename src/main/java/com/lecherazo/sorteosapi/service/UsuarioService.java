package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.ConfirmarRecuperacionDTO;
import com.lecherazo.sorteosapi.dto.UsuarioCreateDTO;
import com.lecherazo.sorteosapi.dto.UsuarioDTO;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Random;

@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final Random random = new Random();

    public UsuarioService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder, EmailService emailService) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    public List<UsuarioDTO> listarTodos() {
        return usuarioRepository.findAll()
                .stream()
                .map(UsuarioDTO::fromEntity)
                .toList();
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

        Usuario guardado = usuarioRepository.save(usuario);
        return UsuarioDTO.fromEntity(guardado);
    }

    public UsuarioDTO actualizar(Long id, UsuarioCreateDTO dto) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado con id " + id));

        usuario.setNombre(dto.getNombre());
        usuario.setCorreo(dto.getCorreo());
        usuario.setTelefono(dto.getTelefono());

        Usuario actualizado = usuarioRepository.save(usuario);
        return UsuarioDTO.fromEntity(actualizado);
    }

    public void eliminar(Long id) {
        if (!usuarioRepository.existsById(id)) {
            throw new RuntimeException("Usuario no encontrado con id " + id);
        }
        usuarioRepository.deleteById(id);
    }

    public void solicitarRecuperacion(String correo) {
        Usuario usuario = usuarioRepository.findByCorreo(correo)
                .orElseThrow(() -> new RuntimeException("No existe una cuenta con ese correo"));

        String codigo = String.format("%06d", random.nextInt(1000000));
        usuario.setCodigoRecuperacion(codigo);
        usuario.setCodigoRecuperacionExpira(LocalDateTime.now().plusMinutes(15));
        usuarioRepository.save(usuario);

        String cuerpo = "Tu código para recuperar tu contraseña es: " + codigo +
                "\n\nEste código vence en 15 minutos. Si no lo solicitaste, ignora este correo.";
        emailService.enviar(usuario.getCorreo(), "Recupera tu contraseña - Lecherazos", cuerpo);
    }

    public void confirmarRecuperacion(ConfirmarRecuperacionDTO dto) {
        Usuario usuario = usuarioRepository.findByCorreo(dto.getCorreo())
                .orElseThrow(() -> new RuntimeException("No existe una cuenta con ese correo"));

        if (usuario.getCodigoRecuperacion() == null || !usuario.getCodigoRecuperacion().equals(dto.getCodigo())) {
            throw new RuntimeException("El código no es válido");
        }

        if (usuario.getCodigoRecuperacionExpira() == null
                || usuario.getCodigoRecuperacionExpira().isBefore(LocalDateTime.now())) {
            throw new RuntimeException("El código ha expirado, solicita uno nuevo");
        }

        usuario.setPassword(passwordEncoder.encode(dto.getNuevaPassword()));
        usuario.setCodigoRecuperacion(null);
        usuario.setCodigoRecuperacionExpira(null);
        usuarioRepository.save(usuario);
    }
}