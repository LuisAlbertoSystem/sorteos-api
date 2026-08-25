package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.Sorteo;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SorteoRepository extends JpaRepository<Sorteo, Long> {
}