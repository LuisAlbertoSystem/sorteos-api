package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.EstadisticasDTO;
import com.lecherazo.sorteosapi.dto.EstadisticasDTO.DiaResumen;
import com.lecherazo.sorteosapi.dto.EstadisticasDTO.SorteoResumen;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Todo con consultas agregadas (COUNT ... GROUP BY): nunca se cargan los boletos en memoria. */
@Service
public class EstadisticasService {

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock reloj;

    public EstadisticasService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                               UsuarioRepository usuarioRepository, Clock reloj) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.usuarioRepository = usuarioRepository;
        this.reloj = reloj;
    }

    @Transactional(readOnly = true)
    public EstadisticasDTO obtener() {
        List<Sorteo> sorteos = sorteoRepository.findAll();

        EstadisticasDTO dto = new EstadisticasDTO();
        dto.setSorteosActivos(sorteos.stream().filter(s -> s.getEstado() == Sorteo.Estado.ACTIVO).count());
        dto.setSorteosFinalizados(sorteos.stream().filter(s -> s.getEstado() == Sorteo.Estado.FINALIZADO).count());

        long vendidos = 0, disponibles = 0, reservadosSinCodigo = 0, pagosPorConfirmar = 0;
        for (Object[] fila : boletoRepository.contarPorEstadoYCodigo()) {
            Boleto.Estado estado = Boleto.Estado.valueOf((String) fila[0]);
            boolean conCodigo = (Boolean) fila[1];
            long n = ((Number) fila[2]).longValue();
            switch (estado) {
                case VENDIDO -> vendidos += n;
                case DISPONIBLE -> disponibles += n;
                case RESERVADO -> {
                    if (conCodigo) pagosPorConfirmar += n; else reservadosSinCodigo += n;
                }
            }
        }
        dto.setNumerosVendidos(vendidos);
        dto.setNumerosDisponibles(disponibles);
        dto.setNumerosReservados(reservadosSinCodigo);
        dto.setPagosPorConfirmar(pagosPorConfirmar);
        dto.setTotalUsuarios(usuarioRepository.count());

        Map<Long, long[]> porSorteo = new HashMap<>(); // [vendidos, reservados]
        for (Object[] fila : boletoRepository.contarPorSorteoYEstado()) {
            long[] c = porSorteo.computeIfAbsent(((Number) fila[0]).longValue(), k -> new long[2]);
            long n = ((Number) fila[2]).longValue();
            if (fila[1] == Boleto.Estado.VENDIDO) c[0] += n;
            else if (fila[1] == Boleto.Estado.RESERVADO) c[1] += n;
        }

        BigDecimal ingresos = BigDecimal.ZERO;
        List<SorteoResumen> resumen = new ArrayList<>();
        for (Sorteo s : sorteos) {
            long[] c = porSorteo.getOrDefault(s.getId(), new long[2]);
            BigDecimal ingresoSorteo = s.getPrecioPorNumero().multiply(BigDecimal.valueOf(c[0]));
            ingresos = ingresos.add(ingresoSorteo);
            resumen.add(new SorteoResumen(s.getId(), s.getTitulo(),
                    s.getEstado() != null ? s.getEstado().name() : null,
                    s.getTotalNumeros(), c[0], c[1], ingresoSorteo));
        }
        dto.setIngresosConfirmados(ingresos);
        dto.setSorteos(resumen);

        // Reservas por día, últimos 7 días (incluye hoy)
        LocalDate hoy = LocalDate.now(reloj);
        Map<LocalDate, Long> porDia = new HashMap<>();
        for (Object[] fila : boletoRepository.contarReservasPorDia(hoy.minusDays(6).atStartOfDay())) {
            LocalDate dia = LocalDate.parse((String) fila[0]);
            porDia.put(dia, ((Number) fila[1]).longValue());
        }
        List<DiaResumen> dias = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = hoy.minusDays(i);
            dias.add(new DiaResumen(d.format(DateTimeFormatter.ofPattern("dd/MM")), porDia.getOrDefault(d, 0L)));
        }
        dto.setReservasUltimos7Dias(dias);

        return dto;
    }
}
