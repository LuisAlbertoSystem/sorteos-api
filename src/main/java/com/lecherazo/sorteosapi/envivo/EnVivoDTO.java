package com.lecherazo.sorteosapi.envivo;

import com.lecherazo.sorteosapi.model.Ajustes;

import java.time.LocalDateTime;

/** Lo que la pantalla de transmisión y la web necesitan saber, sin nada privado. */
public record EnVivoDTO(
        Long sorteoEnAntena,
        boolean qrVisible,
        boolean sonido,
        boolean voz,
        boolean animaciones,
        boolean pausa,
        boolean emergencia,
        String mensajePausa,
        String urlPublica,
        String tema,
        LocalDateTime temaHasta,
        String temaTexto,
        Long repetirDesdeMs,
        boolean juegoClasico,
        boolean juegoLluvia,
        boolean salasGratis,
        boolean pagosAutomaticos,
        boolean experimental) {

    static EnVivoDTO de(Ajustes a, String temaVigente) {
        return new EnVivoDTO(a.getSorteoEnAntena() != null ? a.getSorteoEnAntena().getId() : null,
                a.isQrVisible(), a.isSonido(), a.isVoz(), a.isAnimaciones(), a.isPausa(), a.isEmergencia(),
                a.getMensajePausa(), a.getUrlPublica(), temaVigente, a.getTemaHasta(), a.getTemaTexto(),
                a.getRepetirDesdeMs(), a.isJuegoClasico(), a.isJuegoLluvia(), a.isSalasGratis(),
                a.isPagosAutomaticos(), a.isExperimental());
    }
}
