package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Usuario;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByCorreoIgnoreCase(String correo);

    boolean existsByCorreoIgnoreCase(String correo);

    boolean existsByCorreoIgnoreCaseAndIdNot(String correo, Long id);

    /** Bloquea la fila del usuario: sirve para que sus límites se comprueben de forma atómica. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where lower(u.correo) = lower(:correo)")
    Optional<Usuario> buscarPorCorreoConBloqueo(@Param("correo") String correo);

    /** Invitado del mismo navegador con el mismo alias: se reutiliza en vez de duplicarlo. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.rol = 'INVITADO' and u.dispositivo = :dispositivo and u.nombre = :nombre")
    List<Usuario> buscarInvitado(@Param("dispositivo") String dispositivo, @Param("nombre") String nombre);
}
