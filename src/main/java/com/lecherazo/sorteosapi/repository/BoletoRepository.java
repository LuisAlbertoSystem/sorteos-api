package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Boleto;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface BoletoRepository extends JpaRepository<Boleto, Long> {

    List<Boleto> findBySorteoId(Long sorteoId);

    List<Boleto> findByUsuarioCorreo(String correo);

    List<Boleto> findByEstadoAndCodigoPagoIsNotNull(Boleto.Estado estado);

    boolean existsBySorteoIdAndNumero(Long sorteoId, Integer numero);

    boolean existsByCodigoPago(String codigoPago);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Boleto b WHERE b.sorteo.id = :sorteoId AND b.estado = 'DISPONIBLE'")
    List<Boleto> buscarDisponiblesConBloqueo(@Param("sorteoId") Long sorteoId);

    @Query("SELECT b FROM Boleto b WHERE b.estado = 'RESERVADO' AND b.codigoPago IS NULL AND b.fechaCompra < :limite")
    List<Boleto> buscarReservasVencidas(@Param("limite") LocalDateTime limite);
}
