package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.model.RegistroAuditoria;
import com.lecherazo.sorteosapi.repository.AuditoriaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AuditoriaService {

    private static final int MAX_DETALLE = 500;

    private final AuditoriaRepository repository;
    private final Clock reloj;

    public AuditoriaService(AuditoriaRepository repository, Clock reloj) {
        this.repository = repository;
        this.reloj = reloj;
    }

    /** Se une a la transacción del servicio que la llama: si la operación se deshace, el registro también. */
    @Transactional
    public void registrar(String correo, String accion, String detalle) {
        RegistroAuditoria r = new RegistroAuditoria();
        r.setFecha(LocalDateTime.now(reloj));
        r.setCorreo(correo);
        r.setAccion(accion);
        r.setDetalle(detalle != null && detalle.length() > MAX_DETALLE ? detalle.substring(0, MAX_DETALLE - 1) + "…" : detalle);
        repository.save(r);
    }

    @Transactional(readOnly = true)
    public List<RegistroAuditoria> ultimos() {
        return repository.findTop200ByOrderByFechaDesc();
    }
}
