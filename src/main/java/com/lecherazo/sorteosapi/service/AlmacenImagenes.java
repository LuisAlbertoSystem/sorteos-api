package com.lecherazo.sorteosapi.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * Guarda imágenes subidas. Verifica el contenido real del archivo (firma binaria),
 * no solo el Content-Type que envía el cliente, y usa un nombre generado (sin espacios
 * ni caracteres raros del archivo original).
 */
@Component
public class AlmacenImagenes {

    private static final long MAX_BYTES = 5L * 1024 * 1024;

    @Value("${app.upload.dir}")
    private String uploadDir;

    public String guardar(MultipartFile archivo, String prefijo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new RuntimeException("Selecciona una imagen");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new RuntimeException("La imagen supera los 5 MB");
        }

        byte[] datos;
        try {
            datos = archivo.getBytes();
        } catch (IOException e) {
            throw new RuntimeException("No se pudo leer la imagen");
        }

        String extension = detectarExtension(datos);
        if (extension == null) {
            throw new RuntimeException("Formato no permitido. Usa JPG, PNG, WEBP o GIF");
        }

        String nombre = prefijo + "_" + UUID.randomUUID() + "." + extension;
        try {
            Path carpeta = Paths.get(uploadDir);
            Files.createDirectories(carpeta);
            Files.write(carpeta.resolve(nombre), datos);
        } catch (IOException e) {
            throw new RuntimeException("Error al guardar la imagen");
        }
        return "/uploads/" + nombre;
    }

    private String detectarExtension(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8 && (d[2] & 0xFF) == 0xFF) return "jpg";
        if (d.length >= 8 && (d[0] & 0xFF) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "png";
        if (d.length >= 6 && d[0] == 'G' && d[1] == 'I' && d[2] == 'F' && d[3] == '8') return "gif";
        if (d.length >= 12 && d[0] == 'R' && d[1] == 'I' && d[2] == 'F' && d[3] == 'F'
                && d[8] == 'W' && d[9] == 'E' && d[10] == 'B' && d[11] == 'P') return "webp";
        return null;
    }
}
