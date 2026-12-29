package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.ResultadoSorteo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ResultadoSorteoRepository extends JpaRepository<ResultadoSorteo, Long> {

    @Query("select r from ResultadoSorteo r join fetch r.usuario where r.sorteo.id = :sorteoId order by r.posicion")
    List<ResultadoSorteo> delSorteo(@Param("sorteoId") Long sorteoId);

    @Query("select r from ResultadoSorteo r where r.sorteo.id in :ids order by r.sorteo.id, r.posicion")
    List<ResultadoSorteo> deSorteos(@Param("ids") Collection<Long> ids);
}
