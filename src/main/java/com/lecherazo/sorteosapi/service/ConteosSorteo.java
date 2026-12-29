package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.SorteoDTO.Conteos;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Vendidos, reservados y disponibles por sorteo, con una sola consulta agregada (sin N+1). */
@Component
public class ConteosSorteo {

    private final BoletoRepository boletoRepository;

    public ConteosSorteo(BoletoRepository boletoRepository) {
        this.boletoRepository = boletoRepository;
    }

    public Conteos de(Long sorteoId) {
        return agrupar(boletoRepository.contarPorEstadoDelSorteo(sorteoId)).getOrDefault(sorteoId, Conteos.VACIO);
    }

    public Map<Long, Conteos> deTodos() {
        return agrupar(boletoRepository.contarPorSorteoYEstado());
    }

    private Map<Long, Conteos> agrupar(List<Object[]> filas) {
        Map<Long, long[]> acumulado = new HashMap<>();
        for (Object[] f : filas) {
            long[] c = acumulado.computeIfAbsent(((Number) f[0]).longValue(), k -> new long[3]);
            long cantidad = ((Number) f[2]).longValue();
            switch ((Boleto.Estado) f[1]) {
                case VENDIDO -> c[0] += cantidad;
                case RESERVADO -> c[1] += cantidad;
                case DISPONIBLE -> c[2] += cantidad;
            }
        }
        Map<Long, Conteos> resultado = new HashMap<>();
        acumulado.forEach((k, c) -> resultado.put(k, new Conteos(c[0], c[1], c[2])));
        return resultado;
    }
}
