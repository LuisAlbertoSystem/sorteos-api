package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Sorteo;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SorteoRepository extends JpaRepository<Sorteo, Long> {

    /** Bloqueo exclusivo: cerrar, editar, cancelar y sortear. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sorteo s where s.id = :id")
    Optional<Sorteo> buscarConBloqueoExclusivo(@Param("id") Long id);

    /** Bloqueo compartido: lo toman a la vez compras y pagos; solo choca con el exclusivo. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from Sorteo s where s.id = :id")
    Optional<Sorteo> buscarConBloqueoCompartido(@Param("id") Long id);

    @Query("select s from Sorteo s where s.estado = 'CERRADO' and s.rondaFaro is not null")
    List<Sorteo> buscarCerrados();

    boolean existsByGanadorId(Long usuarioId);

    @Query("select s from Sorteo s left join fetch s.ganador order by s.id desc")
    List<Sorteo> listarConGanador();

    @Query("select s from Sorteo s left join fetch s.ganador where s.id = :id")
    Optional<Sorteo> buscarConGanador(@Param("id") Long id);

    @Query("select s from Sorteo s left join fetch s.ganador where s.codigo = :codigo")
    Optional<Sorteo> buscarPorCodigo(@Param("codigo") String codigo);

    boolean existsByCodigo(String codigo);

    /** Salas gratuitas con hora de cierre ya cumplida. */
    @Query("select s from Sorteo s where s.estado = 'ACTIVO' and s.acceso = 'GRATIS' and s.fechaSorteo is not null and s.fechaSorteo <= :ahora")
    List<Sorteo> gratisPorCerrar(@Param("ahora") java.time.LocalDateTime ahora);
}
