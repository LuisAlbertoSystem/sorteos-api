package com.lecherazo.sorteosapi.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class AlmacenImagenesTest {

    @TempDir
    Path carpeta;

    private AlmacenImagenes almacen() {
        AlmacenImagenes a = new AlmacenImagenes();
        ReflectionTestUtils.setField(a, "uploadDir", carpeta.toString());
        return a;
    }

    @Test
    void aceptaPngPorSuFirmaBinaria() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        MockMultipartFile f = new MockMultipartFile("archivo", "../../malo.html", "image/png", png);
        String url = almacen().guardar(f, "qr_pago");
        assertTrue(url.startsWith("/uploads/qr_pago_"));
        assertTrue(url.endsWith(".png"));
        assertFalse(url.contains(".."));
    }

    @Test
    void rechazaUnHtmlDisfrazadoDeImagen() {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes();
        MockMultipartFile f = new MockMultipartFile("archivo", "foto.png", "image/png", html);
        RuntimeException ex = assertThrows(RuntimeException.class, () -> almacen().guardar(f, "sorteo_1"));
        assertTrue(ex.getMessage().contains("Formato no permitido"));
    }
}
