package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.model.RegistroAuditoria;
import com.lecherazo.sorteosapi.repository.AuditoriaRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AuditoriaService {

    private final AuditoriaRepository repository;

    public AuditoriaService(AuditoriaRepository repository) {
        this.repository = repository;
    }

    public void registrar(String correo, String accion, String detalle) {
        RegistroAuditoria r = new RegistroAuditoria();
        r.setFecha(LocalDateTime.now());
        r.setCorreo(correo);
        r.setAccion(accion);
        r.setDetalle(detalle);
        repository.save(r);
    }

    public List<RegistroAuditoria> ultimos() {
        return repository.findTop200ByOrderByFechaDesc();
    }
}
