package com.lecherazo.sorteosapi.envivo;

import java.time.LocalDateTime;

/** Cambio parcial de los ajustes: lo que viene null no se toca. sorteoEnAntena = 0 saca la sala del aire. */
public record EnVivoCambioDTO(
        Long sorteoEnAntena,
        Boolean qrVisible,
        Boolean sonido,
        Boolean voz,
        Boolean animaciones,
        Boolean pausa,
        Boolean emergencia,
        String mensajePausa,
        String urlPublica,
        String tema,
        LocalDateTime temaHasta,
        String temaTexto,
        Boolean repetir,
        Boolean juegoClasico,
        Boolean juegoLluvia,
        Boolean salasGratis,
        Boolean pagosAutomaticos,
        Boolean experimental) {
}
