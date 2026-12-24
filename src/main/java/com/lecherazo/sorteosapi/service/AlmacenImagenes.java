package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.exception.NoEncontrado;
import com.lecherazo.sorteosapi.exception.ReglaNegocio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Guarda imágenes subidas. Verifica el contenido real del archivo (firma binaria),
 * no solo el Content-Type que envía el cliente, y usa un nombre generado (sin espacios
 * ni caracteres raros del archivo original).
 *
 * Hay dos carpetas: la pública (imágenes de sorteos y QR, servida en /uploads) y la privada de
 * comprobantes de pago, que jamás se sirve como archivo estático.
 */
@Component
public class AlmacenImagenes {

    private static final Logger log = LoggerFactory.getLogger(AlmacenImagenes.class);
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Pattern NOMBRE_SEGURO = Pattern.compile("^[A-Za-z0-9_-]+\\.(jpg|png|gif|webp)$");

    @Value("${app.upload.dir}")
    private String uploadDir;

    @Value("${app.comprobantes.dir:comprobantes}")
    private String comprobantesDir;

    /** Guarda en la carpeta pública y devuelve la URL relativa ({@code /uploads/nombre}). */
    public String guardar(MultipartFile archivo, String prefijo) {
        return "/uploads/" + guardarEn(Paths.get(uploadDir), archivo, prefijo);
    }

    /** Guarda el voucher en la carpeta privada y devuelve solo el nombre del archivo. */
    public String guardarComprobante(MultipartFile archivo, String prefijo) {
        return guardarEn(Paths.get(comprobantesDir), archivo, prefijo);
    }

    /** Guarda la imagen en la carpeta dada y devuelve el nombre generado. */
    public String guardarEn(Path carpeta, MultipartFile archivo, String prefijo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new ReglaNegocio("Selecciona una imagen");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new ReglaNegocio("La imagen supera los 5 MB");
        }

        byte[] datos;
        try {
            datos = archivo.getBytes();
        } catch (IOException e) {
            throw new ReglaNegocio("No se pudo leer la imagen");
        }

        String extension = detectarExtension(datos);
        if (extension == null) {
            throw new ReglaNegocio("Formato no permitido. Usa JPG, PNG, WEBP o GIF");
        }

        String nombre = prefijo + "_" + UUID.randomUUID() + "." + extension;
        try {
            Files.createDirectories(carpeta);
            Files.write(carpeta.resolve(nombre), datos);
        } catch (IOException e) {
            throw new IllegalStateException("Error al guardar la imagen en " + carpeta, e);
        }
        return nombre;
    }

    /** Lee un comprobante guardado. Solo acepta nombres generados por este almacén. */
    public byte[] leerComprobante(String nombre) {
        Path ruta = rutaComprobante(nombre);
        try {
            return Files.readAllBytes(ruta);
        } catch (IOException e) {
            throw new NoEncontrado("No se encontró el comprobante");
        }
    }

    public void borrarComprobante(String nombre) {
        try {
            Files.deleteIfExists(rutaComprobante(nombre));
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo borrar el comprobante {}: {}", nombre, e.getMessage());
        }
    }

    public static String tipoMime(String nombre) {
        String n = nombre.toLowerCase();
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        return "image/jpeg";
    }

    private Path rutaComprobante(String nombre) {
        if (nombre == null || !NOMBRE_SEGURO.matcher(nombre).matches()) {
            throw new NoEncontrado("No se encontró el comprobante");
        }
        Path base = Paths.get(comprobantesDir).toAbsolutePath().normalize();
        Path ruta = base.resolve(nombre).normalize();
        if (!ruta.startsWith(base)) {
            throw new NoEncontrado("No se encontró el comprobante");
        }
        return ruta;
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
