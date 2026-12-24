package com.lecherazo.sorteosapi.envivo;

import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import com.lecherazo.sorteosapi.model.Ajustes;
import com.lecherazo.sorteosapi.repository.AjustesRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.service.AuditoriaService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lee y cambia los ajustes de la transmisión. La lectura pública se guarda un segundo en memoria:
 * con cientos de pantallas preguntando a la vez, la base recibe una consulta por segundo.
 */
@Service
public class AjustesService {

    public static final Set<String> TEMAS = Set.of("AUTO", "NINGUNO", "NAVIDAD", "ANIO_NUEVO", "SAN_VALENTIN",
            "SEMANA_SANTA", "DIA_MADRE", "DIA_PADRE", "FIESTAS_PATRIAS", "HALLOWEEN", "DEPORTES", "ANIVERSARIO");
    private static final Pattern URL = Pattern.compile("https?://[A-Za-z0-9.-]+(:\\d+)?(/[A-Za-z0-9._~/-]*)?");
    private static final long VIGENCIA_MS = 1_000;

    private final AjustesRepository repo;
    private final SorteoRepository sorteoRepository;
    private final AuditoriaService auditoria;
    private final Clock reloj;
    private volatile EnVivoDTO cache;
    private volatile long cacheHasta;

    public AjustesService(AjustesRepository repo, SorteoRepository sorteoRepository, AuditoriaService auditoria, Clock reloj) {
        this.repo = repo;
        this.sorteoRepository = sorteoRepository;
        this.auditoria = auditoria;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public Ajustes leer() {
        return repo.findById(1).orElseGet(Ajustes::new);
    }

    @Transactional(readOnly = true)
    public EnVivoDTO publico() {
        long ahora = reloj.millis();
        EnVivoDTO c = cache;
        if (c != null && ahora < cacheHasta) {
            return c;
        }
        Ajustes a = leer();
        EnVivoDTO nuevo = EnVivoDTO.de(a, temaVigente(a));
        cache = nuevo;
        cacheHasta = ahora + VIGENCIA_MS;
        return nuevo;
    }

    /** Un tema fijado vuelve solo a AUTO cuando pasa su fecha de fin. */
    String temaVigente(Ajustes a) {
        if (a.getTemaHasta() != null && !LocalDateTime.now(reloj).isBefore(a.getTemaHasta())) {
            return "AUTO";
        }
        return a.getTema();
    }

    @Transactional
    public EnVivoDTO cambiar(EnVivoCambioDTO c, String actor) {
        Ajustes a = repo.findById(1).orElseGet(Ajustes::new);
        if (c.sorteoEnAntena() != null) {
            if (c.sorteoEnAntena() == 0) {
                a.setSorteoEnAntena(null);
            } else {
                a.setSorteoEnAntena(sorteoRepository.findById(c.sorteoEnAntena())
                        .orElseThrow(() -> new NoEncontrado("Sorteo no encontrado con id " + c.sorteoEnAntena())));
            }
        }
        if (c.qrVisible() != null) a.setQrVisible(c.qrVisible());
        if (c.sonido() != null) a.setSonido(c.sonido());
        if (c.voz() != null) a.setVoz(c.voz());
        if (c.animaciones() != null) a.setAnimaciones(c.animaciones());
        if (c.pausa() != null) a.setPausa(c.pausa());
        if (c.emergencia() != null) a.setEmergencia(c.emergencia());
        if (c.mensajePausa() != null) a.setMensajePausa(limpiar(c.mensajePausa(), 140));
        if (c.urlPublica() != null) {
            String u = c.urlPublica().trim().replaceAll("/+$", "");
            if (!u.isEmpty() && !URL.matcher(u).matches()) {
                throw new ReglaNegocio("La dirección pública debe empezar con https:// y no tener espacios");
            }
            a.setUrlPublica(u.isEmpty() ? null : u);
        }
        if (c.tema() != null) {
            if (!TEMAS.contains(c.tema())) {
                throw new ReglaNegocio("Tema desconocido: " + c.tema());
            }
            a.setTema(c.tema());
            a.setTemaHasta(c.temaHasta());
        }
        if (c.temaTexto() != null) a.setTemaTexto(limpiar(c.temaTexto(), 80));
        if (Boolean.TRUE.equals(c.repetir())) a.setRepetirDesdeMs(reloj.millis() + 2_000);
        if (c.juegoClasico() != null) a.setJuegoClasico(c.juegoClasico());
        if (c.juegoLluvia() != null) a.setJuegoLluvia(c.juegoLluvia());
        if (c.salasGratis() != null) a.setSalasGratis(c.salasGratis());
        if (c.pagosAutomaticos() != null) {
            if (c.pagosAutomaticos()) {
                throw new ReglaNegocio("Los pagos automáticos no se pueden encender: no hay un proveedor de pago configurado y verificado");
            }
            a.setPagosAutomaticos(false);
        }
        if (c.experimental() != null) a.setExperimental(c.experimental());
        a.setActualizado(LocalDateTime.now(reloj));
        Ajustes guardado = repo.save(a);
        cache = null;
        auditoria.registrar(actor, "EN_VIVO_AJUSTES", c.toString());
        return EnVivoDTO.de(guardado, temaVigente(guardado));
    }

    private static String limpiar(String s, int max) {
        String t = s.replaceAll("[\\p{Cntrl}<>]", "").trim();
        return t.isEmpty() ? null : t.length() > max ? t.substring(0, max) : t;
    }

    /** Solo para pruebas. */
    public void olvidar() {
        cache = null;
    }
}
