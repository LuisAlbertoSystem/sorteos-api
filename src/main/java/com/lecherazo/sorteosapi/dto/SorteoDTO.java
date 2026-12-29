package com.lecherazo.sorteosapi.dto;

import com.lecherazo.sorteosapi.model.Sorteo;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class SorteoDTO {

    /** Cantidad de números por estado, calculada con una consulta agregada. */
    public record Conteos(long vendidos, long reservados, long disponibles) {
        public static final Conteos VACIO = new Conteos(0, 0, 0);
    }

    private Long id;
    private String titulo;
    private String descripcion;
    private String premio;
    private String bases;
    private String imagenUrl;
    private Integer totalNumeros;
    private BigDecimal precioPorNumero;
    private Integer maxPorPersona;
    private long vendidos;
    private long reservados;
    private long disponibles;
    private String estado;
    private String metodo;
    private LocalDateTime fechaSorteo;
    private LocalDateTime fechaCierre;
    private Long rondaFaro;
    private LocalDateTime rondaFaroFecha;
    private Integer numeroGanador;
    private String ganadorNombre;
    private String modalidad;
    private Integer cantidadGanadores;
    private Integer suplentes;
    private String algoritmo;
    private LocalDateTime fechaRealizado;
    /** Todas las posiciones (premios y suplentes); solo en el detalle de un sorteo finalizado. */
    private List<ResultadoDTO> resultados = List.of();
    private String acceso;
    private String codigo;
    private Integer yapas;
    private Boolean yapaRevelada;
    private String premioYapa;
    private List<String> premiosPuestos = List.of();

    public static SorteoDTO fromEntity(Sorteo s, Conteos c) {
        SorteoDTO dto = new SorteoDTO();
        dto.setId(s.getId());
        dto.setTitulo(s.getTitulo());
        dto.setDescripcion(s.getDescripcion());
        dto.setPremio(s.getPremio());
        dto.setBases(s.getBases());
        dto.setImagenUrl(s.getImagenUrl());
        dto.setTotalNumeros(s.getTotalNumeros());
        dto.setPrecioPorNumero(s.getPrecioPorNumero());
        dto.setMaxPorPersona(s.getMaxPorPersona());
        Conteos conteos = c != null ? c : Conteos.VACIO;
        dto.setVendidos(conteos.vendidos());
        dto.setReservados(conteos.reservados());
        dto.setDisponibles(conteos.disponibles());
        dto.setEstado(s.getEstado() != null ? s.getEstado().name() : null);
        dto.setMetodo(s.getMetodo() != null ? s.getMetodo().name() : null);
        dto.setFechaSorteo(s.getFechaSorteo());
        dto.setFechaCierre(s.getFechaCierre());
        dto.setRondaFaro(s.getRondaFaro());
        dto.setRondaFaroFecha(s.getRondaFaroFecha());
        dto.setNumeroGanador(s.getNumeroGanador());
        dto.setGanadorNombre(s.getGanador() != null ? nombrePublico(s.getGanador()) : null);
        dto.setAcceso(s.getAcceso() != null ? s.getAcceso().name() : Sorteo.Acceso.PAGADO.name());
        dto.setCodigo(s.getCodigo());
        dto.setModalidad(s.getModalidad() != null ? s.getModalidad().name() : Sorteo.Modalidad.CLASICO.name());
        dto.setCantidadGanadores(s.getCantidadGanadores());
        dto.setSuplentes(s.getSuplentes());
        dto.setAlgoritmo(s.getAlgoritmo());
        dto.setFechaRealizado(s.getFechaRealizado());
        dto.setYapas(s.getYapas());
        dto.setYapaRevelada(Boolean.TRUE.equals(s.getYapaRevelada()));
        dto.setPremioYapa(s.getPremioYapa());
        dto.setPremiosPuestos(s.listaPremiosPuestos());
        return dto;
    }

    /** El alias de un invitado se muestra tal cual (lo eligió para eso); un nombre real, abreviado. */
    public static String nombrePublico(com.lecherazo.sorteosapi.model.Usuario u) {
        return u.esInvitado() ? u.getNombre() : abreviarNombre(u.getNombre());
    }

    /** «Ana María Pérez» pasa a «Ana M.»: el nombre y la inicial del segundo término. */
    public static String abreviarNombre(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return null;
        }
        String[] partes = nombre.trim().split("\\s+");
        if (partes.length == 1) {
            return partes[0];
        }
        return partes[0] + " " + partes[1].substring(0, 1).toUpperCase() + ".";
    }
}
