package com.lecherazo.sorteosapi.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Punto único para enviar correos. Si se llama dentro de una transacción, el correo sale solo
 * DESPUÉS de confirmarla (si se deshace, no se avisa de algo que no pasó) y siempre en un hilo
 * aparte, así que un SMTP lento o caído nunca retrasa ni rompe la operación.
 */
@Service
public class EmailService {

    private final EnvioCorreo envio;

    public EmailService(EnvioCorreo envio) {
        this.envio = envio;
    }

    public void enviar(String destinatario, String asunto, String cuerpo) {
        // Los invitados de salas gratuitas no tienen correo: su resultado lo ven en la sala
        if (destinatario == null || destinatario.endsWith(com.lecherazo.sorteosapi.gratis.ParticipacionGratisService.DOMINIO_INVITADO)) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    envio.enviar(destinatario, asunto, cuerpo);
                }
            });
        } else {
            envio.enviar(destinatario, asunto, cuerpo);
        }
    }
}
