package com.lecherazo.sorteosapi.service;

import com.lecherazo.sorteosapi.dto.ReportarPagoDTO;
import com.lecherazo.sorteosapi.model.Boleto;
import com.lecherazo.sorteosapi.model.Usuario;
import com.lecherazo.sorteosapi.repository.BoletoRepository;
import com.lecherazo.sorteosapi.repository.SorteoRepository;
import com.lecherazo.sorteosapi.repository.UsuarioRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BoletoServiceTest {

    private Boleto reservadoDe(String correo) {
        Usuario u = new Usuario();
        u.setCorreo(correo);
        Boleto b = new Boleto();
        b.setId(1L);
        b.setNumero(3);
        b.setEstado(Boleto.Estado.RESERVADO);
        b.setUsuario(u);
        return b;
    }

    private ReportarPagoDTO pago(String codigo) {
        ReportarPagoDTO dto = new ReportarPagoDTO();
        dto.setCodigoPago(codigo);
        return dto;
    }

    @Test
    void rechazaCodigoQueNoTieneSeisDigitos() {
        BoletoRepository boletos = mock(BoletoRepository.class);
        when(boletos.findById(1L)).thenReturn(Optional.of(reservadoDe("a@a.com")));
        BoletoService servicio = new BoletoService(boletos, mock(SorteoRepository.class), mock(UsuarioRepository.class), mock(EmailService.class));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> servicio.reportarPago(1L, "a@a.com", pago("12AB56")));
        assertTrue(ex.getMessage().contains("6 dígitos"));
    }

    @Test
    void rechazaUnCodigoYaUsadoEnOtraCompra() {
        BoletoRepository boletos = mock(BoletoRepository.class);
        when(boletos.findById(1L)).thenReturn(Optional.of(reservadoDe("a@a.com")));
        when(boletos.existsByCodigoPago("654321")).thenReturn(true);
        BoletoService servicio = new BoletoService(boletos, mock(SorteoRepository.class), mock(UsuarioRepository.class), mock(EmailService.class));

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> servicio.reportarPago(1L, "a@a.com", pago("654321")));
        assertTrue(ex.getMessage().contains("ya fue reportado"));
    }

    @Test
    void confirmarPagoEnviaCorreoAlCliente() {
        BoletoRepository boletos = mock(BoletoRepository.class);
        EmailService email = mock(EmailService.class);
        Boleto b = reservadoDe("cliente@correo.com");
        b.setCodigoPago("111222");
        b.getUsuario().setNombre("Luis");
        b.setSorteo(new com.lecherazo.sorteosapi.model.Sorteo());
        b.getSorteo().setTitulo("Moto");
        when(boletos.findById(1L)).thenReturn(Optional.of(b));
        when(boletos.save(any(Boleto.class))).thenAnswer(inv -> inv.getArgument(0));

        new BoletoService(boletos, mock(SorteoRepository.class), mock(UsuarioRepository.class), email).confirmarPago(1L);

        verify(email).enviar(eq("cliente@correo.com"), contains("Pago confirmado"), contains("Moto"));
    }
}
