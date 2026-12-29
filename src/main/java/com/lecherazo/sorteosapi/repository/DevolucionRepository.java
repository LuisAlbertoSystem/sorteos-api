package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Devolucion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DevolucionRepository extends JpaRepository<Devolucion, Long> {

    boolean existsByUsuarioId(Long usuarioId);

    @Query("select d from Devolucion d join fetch d.sorteo join fetch d.usuario order by d.creada desc")
    List<Devolucion> listarTodasConDetalle();
}
