package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Boleto;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface BoletoRepository extends JpaRepository<Boleto, Long> {

    // ------------------------------------------------------------ compra

    /**
     * Elige al azar hasta {@code n} números libres y los bloquea. SKIP LOCKED: si otra compra ya
     * tiene bloqueado un número, este lo salta en vez de esperar; nunca se bloquea el sorteo entero.
     */
    @Query(value = "SELECT * FROM boletos WHERE sorteo_id = :sorteoId AND estado = 'DISPONIBLE' "
            + "ORDER BY random() LIMIT :n FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<Boleto> elegirDisponiblesAlAzar(@Param("sorteoId") Long sorteoId, @Param("n") int n);

    /** Bloquea esos números concretos (en orden ascendente para evitar bloqueos cruzados). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Boleto b where b.sorteo.id = :sorteoId and b.numero in :numeros order by b.numero")
    List<Boleto> bloquearNumeros(@Param("sorteoId") Long sorteoId, @Param("numeros") Collection<Integer> numeros);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Boleto b where b.id in :ids order by b.id")
    List<Boleto> bloquearPorIds(@Param("ids") Collection<Long> ids);

    @Query("select distinct b.sorteo.id from Boleto b where b.id in :ids order by b.sorteo.id")
    List<Long> sorteosDe(@Param("ids") Collection<Long> ids);

    @Query("select count(b) from Boleto b where b.usuario.id = :usuarioId and b.sorteo.id = :sorteoId "
            + "and b.estado in ('RESERVADO', 'VENDIDO')")
    long contarDelUsuarioEnSorteo(@Param("usuarioId") Long usuarioId, @Param("sorteoId") Long sorteoId);

    @Query("select count(b) from Boleto b where b.usuario.id = :usuarioId and b.estado = 'RESERVADO' and b.codigoPago is null")
    long contarReservasSinPagar(@Param("usuarioId") Long usuarioId);

    // ------------------------------------------------------------ pagos

    boolean existsByCodigoPagoAndIdNotIn(String codigoPago, Collection<Long> ids);

    boolean existsByComprobante(String comprobante);

    boolean existsByUsuarioId(Long usuarioId);

    /** Serializa las comprobaciones de un mismo código de operación entre transacciones. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(:codigo))) AS t", nativeQuery = true)
    Integer bloquearCodigo(@Param("codigo") String codigo);

    @Query("select count(b) from Boleto b where b.sorteo.id = :sorteoId and b.estado = 'RESERVADO' and b.codigoPago is not null")
    long contarPagosPendientes(@Param("sorteoId") Long sorteoId);

    // ------------------------------------------------------------ consultas con datos para mostrar

    @Query("select b from Boleto b join fetch b.sorteo left join fetch b.usuario order by b.id")
    List<Boleto> listarTodosConDetalle();

    @Query("select b from Boleto b join fetch b.sorteo left join fetch b.usuario where b.sorteo.id = :sorteoId order by b.numero")
    List<Boleto> listarPorSorteoConDetalle(@Param("sorteoId") Long sorteoId);

    @Query("select b from Boleto b join fetch b.sorteo where b.usuario.id = :usuarioId order by b.id desc")
    List<Boleto> listarDelUsuario(@Param("usuarioId") Long usuarioId);

    @Query("select b from Boleto b join fetch b.sorteo left join fetch b.usuario "
            + "where b.estado = 'RESERVADO' and b.codigoPago is not null order by b.fechaReporte, b.id")
    List<Boleto> listarPendientesDeConfirmar();

    @Query("select b from Boleto b join fetch b.sorteo left join fetch b.usuario where b.id = :id")
    java.util.Optional<Boleto> buscarConDetalle(@Param("id") Long id);

    @Query("select b from Boleto b join fetch b.sorteo left join fetch b.usuario where b.id in :ids order by b.id")
    List<Boleto> buscarConDetalle(@Param("ids") Collection<Long> ids);

    /** Para el CSV: solo lo que no está libre, con comprador y sorteo en la misma consulta. */
    @Query("select b from Boleto b join fetch b.sorteo s left join fetch b.usuario "
            + "where b.estado <> 'DISPONIBLE' order by s.id, b.numero")
    List<Boleto> listarOcupadosParaReporte();

    // ------------------------------------------------------------ cierre, cancelación, sorteo

    @Query("select b.numero from Boleto b where b.sorteo.id = :sorteoId and b.estado = 'VENDIDO' order by b.numero")
    List<Integer> numerosVendidos(@Param("sorteoId") Long sorteoId);

    @Query("select b from Boleto b join fetch b.usuario where b.sorteo.id = :sorteoId and b.estado = :estado order by b.numero")
    List<Boleto> listarConUsuarioPorEstado(@Param("sorteoId") Long sorteoId, @Param("estado") Boleto.Estado estado);

    @Query("select b from Boleto b join fetch b.usuario where b.sorteo.id = :sorteoId and b.numero = :numero")
    java.util.Optional<Boleto> buscarConUsuario(@Param("sorteoId") Long sorteoId, @Param("numero") Integer numero);

    @Modifying
    @Query("update Boleto b set b.estado = 'DISPONIBLE', b.usuario = null, b.fechaCompra = null, b.codigoPago = null, "
            + "b.fechaReporte = null, b.comprobante = null where b.sorteo.id = :sorteoId and b.estado = 'RESERVADO'")
    int liberarReservasDelSorteo(@Param("sorteoId") Long sorteoId);

    @Modifying
    @Query("delete from Boleto b where b.sorteo.id = :sorteoId and b.numero >= :desde")
    int borrarDesdeNumero(@Param("sorteoId") Long sorteoId, @Param("desde") Integer desde);

    @Modifying
    @Query("delete from Boleto b where b.sorteo.id = :sorteoId")
    int borrarDelSorteo(@Param("sorteoId") Long sorteoId);

    @Query("select count(b) from Boleto b where b.sorteo.id = :sorteoId and b.numero >= :desde and b.estado <> 'DISPONIBLE'")
    long contarOcupadosDesde(@Param("sorteoId") Long sorteoId, @Param("desde") Integer desde);

    @Query("select count(b) from Boleto b where b.sorteo.id = :sorteoId and b.estado <> 'DISPONIBLE'")
    long contarOcupados(@Param("sorteoId") Long sorteoId);

    /** Crea de un golpe los números [desde, hasta) como DISPONIBLES. */
    @Modifying
    @Query(value = "INSERT INTO boletos (sorteo_id, numero, estado) "
            + "SELECT :sorteoId, g, 'DISPONIBLE' FROM generate_series(:desde, :hasta - 1) AS g", nativeQuery = true)
    int crearNumeros(@Param("sorteoId") Long sorteoId, @Param("desde") int desde, @Param("hasta") int hasta);

    boolean existsBySorteoIdAndNumero(Long sorteoId, Integer numero);

    // ------------------------------------------------------------ conteos agregados

    /** Cada fila: [sorteoId, estado, cantidad]. */
    @Query("select b.sorteo.id, b.estado, count(b) from Boleto b group by b.sorteo.id, b.estado")
    List<Object[]> contarPorSorteoYEstado();

    @Query("select b.sorteo.id, b.estado, count(b) from Boleto b where b.sorteo.id = :sorteoId group by b.sorteo.id, b.estado")
    List<Object[]> contarPorEstadoDelSorteo(@Param("sorteoId") Long sorteoId);

    /** Cada fila: [estado, tieneCodigo, cantidad]. */
    @Query(value = "SELECT estado, (codigo_pago IS NOT NULL AND codigo_pago <> '') AS con_codigo, count(*) "
            + "FROM boletos GROUP BY estado, (codigo_pago IS NOT NULL AND codigo_pago <> '')", nativeQuery = true)
    List<Object[]> contarPorEstadoYCodigo();

    /** Cada fila: [fecha como texto AAAA-MM-DD, cantidad] de reservas hechas desde la fecha dada. */
    @Query(value = "SELECT to_char(fecha_compra, 'YYYY-MM-DD') AS dia, count(*) FROM boletos "
            + "WHERE fecha_compra >= :desde GROUP BY to_char(fecha_compra, 'YYYY-MM-DD')", nativeQuery = true)
    List<Object[]> contarReservasPorDia(@Param("desde") LocalDateTime desde);

    /** Una cadena D/R/V con un carácter por número, en orden. */
    @Query(value = "SELECT string_agg(CASE estado WHEN 'DISPONIBLE' THEN 'D' WHEN 'RESERVADO' THEN 'R' ELSE 'V' END, '' ORDER BY numero) "
            + "FROM boletos WHERE sorteo_id = :sorteoId", nativeQuery = true)
    String mapaDeEstados(@Param("sorteoId") Long sorteoId);

    // ------------------------------------------------------------ limpieza de reservas vencidas

    @Query(value = "SELECT * FROM boletos WHERE estado = 'RESERVADO' AND codigo_pago IS NULL AND fecha_compra < :limite "
            + "FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<Boleto> buscarReservasVencidasConBloqueo(@Param("limite") LocalDateTime limite);

    /** Para la Lluvia de nombres: cuántos números vendidos tiene cada persona (sin correos ni teléfonos). */
    @Query("select b.usuario.id, b.usuario.nombre, count(b), b.usuario.rol from Boleto b where b.sorteo.id = :sorteoId "
            + "and b.estado = 'VENDIDO' group by b.usuario.id, b.usuario.nombre, b.usuario.rol order by count(b) desc, b.usuario.id")
    List<Object[]> participantesPorPersona(@Param("sorteoId") Long sorteoId);

    @Query("select b from Boleto b where b.usuario.id = :usuarioId and b.sorteo.id = :sorteoId order by b.numero")
    List<Boleto> delUsuarioEnSorteo(@Param("usuarioId") Long usuarioId, @Param("sorteoId") Long sorteoId);

    /** Los últimos en entrar, para la bienvenida en pantalla. */
    @Query("select b from Boleto b join fetch b.usuario where b.sorteo.id = :sorteoId and b.estado = 'VENDIDO' "
            + "order by b.fechaCompra desc, b.id desc")
    List<Boleto> ultimosVendidos(@Param("sorteoId") Long sorteoId, org.springframework.data.domain.Pageable pagina);
}
