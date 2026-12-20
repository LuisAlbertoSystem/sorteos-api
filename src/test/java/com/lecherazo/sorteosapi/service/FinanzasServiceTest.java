package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Sorteo;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.DevolucionRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FinanzasServiceTest {

    @Test
    void reporteCsvEscapaSeparadoresYOmiteDisponibles() {
        BoletoRepository boletos = mock(BoletoRepository.class);
        Sorteo s = new Sorteo();
        s.setTitulo("Moto; 0 km");
        s.setPrecioPorNumero(new BigDecimal("10.00"));
        Usuario u = new Usuario();
        u.setNombre("Ana");
        u.setCorreo("ana@correo.com");

        Boleto vendido = new Boleto();
        vendido.setEstado(Boleto.Estado.VENDIDO);
        vendido.setNumero(7);
        vendido.setSorteo(s);
        vendido.setUsuario(u);
        vendido.setCodigoPago("123456");

        Boleto libre = new Boleto();
        libre.setEstado(Boleto.Estado.DISPONIBLE);
        libre.setNumero(8);
        libre.setSorteo(s);

        when(boletos.findAll()).thenReturn(List.of(vendido, libre));
        FinanzasService servicio = new FinanzasService(mock(DevolucionRepository.class), boletos, mock(AuditoriaService.class));

        String csv = servicio.reporteVentasCsv();
        String[] lineas = csv.replace("\uFEFF", "").split("\n");
        assertEquals(2, lineas.length, "encabezado + una fila (el disponible no entra)");
        assertTrue(lineas[1].startsWith("\"Moto; 0 km\";7;VENDIDO;Ana;ana@correo.com"));
    }
}
