package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class LimpiezaReservasService {

    private final BoletoRepository boletoRepository;

    @Value("${app.reserva.minutos-expiracion}")
    private int minutosExpiracion;

    public LimpiezaReservasService(BoletoRepository boletoRepository) {
        this.boletoRepository = boletoRepository;
    }

    @Scheduled(fixedRate = 5 * 60 * 1000) // corre cada 5 minutos
    @Transactional
    public void liberarReservasVencidas() {
        LocalDateTime limite = LocalDateTime.now().minusMinutes(minutosExpiracion);
        List<Boleto> vencidos = boletoRepository.buscarReservasVencidas(limite);

        for (Boleto b : vencidos) {
            b.setEstado(Boleto.Estado.DISPONIBLE);
            b.setUsuario(null);
            b.setFechaCompra(null);
        }

        if (!vencidos.isEmpty()) {
            boletoRepository.saveAll(vencidos);
        }
    }
}