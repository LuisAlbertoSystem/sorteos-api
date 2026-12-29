package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Sorteo;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SorteoRepository extends JpaRepository<Sorteo, Long> {

    /** Los últimos sorteos terminados, para el muro de ganadores. */
    @Query("SELECT s FROM Sorteo s WHERE s.estado = com.lecherazo.sorteosapi.model.Sorteo.Estado.FINALIZADO "
            + "ORDER BY s.fechaRealizado DESC NULLS LAST, s.id DESC")
    List<Sorteo> ultimosFinalizados(Pageable pagina);

    /** Bloqueo exclusivo: cerrar, editar, cancelar y sortear. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sorteo s where s.id = :id")
    Optional<Sorteo> buscarConBloqueoExclusivo(@Param("id") Long id);

    /**
     * Entrada a una sala gratuita: candado compartido en memoria de PostgreSQL (advisory). Cientos
     * de entradas a la vez no se estorban (un FOR SHARE sobre la misma fila sí se encolaba), y el
     * cierre o la cancelación esperan a que terminen las que ya empezaron.
     */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock_shared(hashtext('sala:' || CAST(:id AS text)))) AS t", nativeQuery = true)
    Integer entradaCompartida(@Param("id") Long id);

    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext('sala:' || CAST(:id AS text)))) AS t", nativeQuery = true)
    Integer entradaExclusiva(@Param("id") Long id);

    /** Para cerrar o cancelar: primero detiene las entradas gratuitas en curso, luego bloquea la fila. */
    default Optional<Sorteo> bloquearParaCambiar(Long id) {
        entradaExclusiva(id);
        return buscarConBloqueoExclusivo(id);
    }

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
