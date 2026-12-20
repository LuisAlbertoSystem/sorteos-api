package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Devolucion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DevolucionRepository extends JpaRepository<Devolucion, Long> {
    List<Devolucion> findByEstadoOrderByCreadaDesc(Devolucion.Estado estado);
    List<Devolucion> findAllByOrderByCreadaDesc();
}
