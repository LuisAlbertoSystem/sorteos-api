package com.lecherazo.sorteosapi.repository;

import com.lecherazo.sorteosapi.model.RegistroAuditoria;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditoriaRepository extends JpaRepository<RegistroAuditoria, Long> {
    List<RegistroAuditoria> findTop200ByOrderByFechaDesc();
}
