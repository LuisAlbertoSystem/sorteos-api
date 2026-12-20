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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class EstadisticasService {

    private final SorteoRepository sorteoRepository;
    private final BoletoRepository boletoRepository;
    private final UsuarioRepository usuarioRepository;

    public EstadisticasService(SorteoRepository sorteoRepository, BoletoRepository boletoRepository,
                               UsuarioRepository usuarioRepository) {
        this.sorteoRepository = sorteoRepository;
        this.boletoRepository = boletoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(readOnly = true)
    public EstadisticasDTO obtener() {
        List<Sorteo> sorteos = sorteoRepository.findAll();
        List<Boleto> boletos = boletoRepository.findAll();

        EstadisticasDTO dto = new EstadisticasDTO();
        dto.setSorteosActivos(sorteos.stream().filter(s -> s.getEstado() == Sorteo.Estado.ACTIVO).count());
        dto.setSorteosFinalizados(sorteos.stream().filter(s -> s.getEstado() == Sorteo.Estado.FINALIZADO).count());
        dto.setNumerosVendidos(contar(boletos, Boleto.Estado.VENDIDO));
        dto.setNumerosDisponibles(contar(boletos, Boleto.Estado.DISPONIBLE));
        dto.setNumerosReservados(boletos.stream()
                .filter(b -> b.getEstado() == Boleto.Estado.RESERVADO && sinCodigo(b)).count());
        dto.setPagosPorConfirmar(boletos.stream()
                .filter(b -> b.getEstado() == Boleto.Estado.RESERVADO && !sinCodigo(b)).count());
        dto.setTotalUsuarios(usuarioRepository.count());

        Map<Long, List<Boleto>> porSorteo = boletos.stream()
                .filter(b -> b.getSorteo() != null)
                .collect(Collectors.groupingBy(b -> b.getSorteo().getId()));

        BigDecimal ingresos = BigDecimal.ZERO;
        List<SorteoResumen> resumen = new ArrayList<>();
        for (Sorteo s : sorteos) {
            List<Boleto> bs = porSorteo.getOrDefault(s.getId(), List.of());
            long vendidos = contar(bs, Boleto.Estado.VENDIDO);
            BigDecimal ingresoSorteo = s.getPrecioPorNumero().multiply(BigDecimal.valueOf(vendidos));
            ingresos = ingresos.add(ingresoSorteo);
            resumen.add(new SorteoResumen(s.getId(), s.getTitulo(),
                    s.getEstado() != null ? s.getEstado().name() : null,
                    s.getTotalNumeros(), vendidos, contar(bs, Boleto.Estado.RESERVADO), ingresoSorteo));
        }
        dto.setIngresosConfirmados(ingresos);
        dto.setSorteos(resumen);

        // Reservas por día, últimos 7 días (incluye hoy)
        LocalDate hoy = LocalDate.now();
        Map<LocalDate, Long> porDia = boletos.stream()
                .filter(b -> b.getFechaCompra() != null)
                .collect(Collectors.groupingBy(b -> b.getFechaCompra().toLocalDate(), Collectors.counting()));
        List<DiaResumen> dias = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate d = hoy.minusDays(i);
            dias.add(new DiaResumen(d.format(DateTimeFormatter.ofPattern("dd/MM")), porDia.getOrDefault(d, 0L)));
        }
        dto.setReservasUltimos7Dias(dias);

        return dto;
    }

    private boolean sinCodigo(Boleto b) {
        return b.getCodigoPago() == null || b.getCodigoPago().isBlank();
    }

    private long contar(List<Boleto> boletos, Boleto.Estado estado) {
        return boletos.stream().filter(b -> b.getEstado() == estado).count();
    }
}
